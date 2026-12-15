package com.idverify.verification.service;

import static com.idverify.support.VerificationFixture.copyResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.idverify.client.copydetection.dto.CopyDetectionRequest;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import com.idverify.queue.redis.RetainPendingException;
import com.idverify.support.VerificationFixture;
import com.idverify.support.VerificationFixture.WebUser;
import com.idverify.verification.domain.CopyCheckVerdict;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import feign.Request;
import feign.RetryableException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CopyCheckServiceTest {

    private final VerificationFixture f = new VerificationFixture();
    private String copyKey;
    private WebUser user;
    private String jobId;
    private String transactionId;

    @BeforeEach
    void setUp() {
        copyKey = f.properties.getCopyCheck().getReconcileKey();
        user = f.newWebUser("user-1");
        jobId = f.submit(user, IdCardType.RESIDENT_REGISTRATION);
        transactionId = f.repository.get(jobId).getTransactionId();
    }

    @Test
    void realResultPassesAndKeepsImageForOcr() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, true, 0.95));

        f.copyCheckService.handle(jobId);

        ArgumentCaptor<CopyDetectionRequest> request = ArgumentCaptor.forClass(CopyDetectionRequest.class);
        verify(f.copyClient).analyze(eq(transactionId), request.capture());
        assertThat(Base64.getDecoder().decode(request.getValue().getImageBase64())).isEqualTo(VerificationFixture.IMAGE);
        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_PASSED);
        assertThat(record.getNextAction()).isEqualTo(NextAction.WAIT);
        assertThat(record.getCopyCheckVerdict()).isEqualTo(CopyCheckVerdict.REAL);
        assertThat(f.repository.hasImage(jobId)).isTrue();
    }

    @Test
    void copyVerdictRejectsWithRetakeAndDeletesImage() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, false, 0.95));

        f.copyCheckService.handle(jobId);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_REJECTED);
        assertThat(record.getNextAction()).isEqualTo(NextAction.RETAKE);
        assertThat(record.getReasonCode()).isEqualTo(ReasonCode.COPY_SUSPECTED);
        assertThat(record.getCopyCheckVerdict()).isEqualTo(CopyCheckVerdict.COPY);
        assertThat(f.repository.hasImage(jobId)).isFalse();
    }

    @Test
    void lowScoreOrUnsuccessfulAnalysisIsUndetermined() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, true, 0.50));

        f.copyCheckService.handle(jobId);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_REJECTED);
        assertThat(record.getReasonCode()).isEqualTo(ReasonCode.COPY_CHECK_UNDETERMINED);
        assertThat(record.getNextAction()).isEqualTo(NextAction.RETAKE);
    }

    @Test
    void ambiguousOutcomeIsRetainedPendingAndResolvedByInquiryWithoutResend() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        IdVerificationRecord pending = f.repository.get(jobId);
        assertThat(pending.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_RESULT_PENDING);
        assertThat(pending.getNextAction()).isEqualTo(NextAction.WAIT);
        assertThat(pending.getReasonCode()).isEqualTo(ReasonCode.COPY_CHECK_RESULT_CONFIRMING);
        assertThat(pending.getReasonCode().getDefaultMessage()).contains("결과 확인 중");
        assertThat(f.registry.contains(copyKey, jobId)).isTrue();

        when(f.copyClient.getResult(transactionId)).thenReturn(copyResponse(true, true, 0.91));
        f.copyCheckService.handle(jobId);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_PASSED);
        assertThat(f.registry.contains(copyKey, jobId)).isFalse();
        verify(f.copyClient, times(1)).analyze(any(), any());
    }

    @Test
    void server5xxIsAmbiguousToo() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(new ExternalSolutionException(
                ErrorCode.COPY_DETECTION_SOLUTION_ERROR, "COPY", 503, true, "unavailable"));

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_RESULT_PENDING);
    }

    @Test
    void emptyBodyIsAmbiguous() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(null);

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_RESULT_PENDING);
    }

    @Test
    void inquiryNotFoundResendsExactlyOnce() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        when(f.copyClient.getResult(transactionId)).thenThrow(notFound());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        assertThat(f.repository.get(jobId).isCopyCheckResent()).isTrue();

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        verify(f.copyClient, times(2)).analyze(any(), any());
    }

    @Test
    void inquiryNotFoundThenResendSucceeds() {
        when(f.copyClient.analyze(eq(transactionId), any()))
                .thenThrow(timeout())
                .thenReturn(copyResponse(true, false, 0.10));
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        when(f.copyClient.getResult(transactionId)).thenThrow(notFound());

        f.copyCheckService.handle(jobId);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_REJECTED);
    }

    @Test
    void inquiryErrorStaysPending() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        when(f.copyClient.getResult(transactionId)).thenThrow(timeout());

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_RESULT_PENDING);
        assertThat(record.getCopyCheckReconcileAttempts()).isEqualTo(1);
    }

    @Test
    void deadlineFailsJobForDeadLetterAndRetryRequeues() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        f.clock.advance(Duration.ofMinutes(6));
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(CopyCheckUnresolvedException.class);

        IdVerificationRecord failed = f.repository.get(jobId);
        assertThat(failed.getStatus()).isEqualTo(VerificationStatus.FAILED);
        assertThat(failed.getReasonCode()).isEqualTo(ReasonCode.COPY_CHECK_UNRESOLVED);
        assertThat(failed.getNextAction()).isEqualTo(NextAction.RETRY);
        assertThat(f.registry.contains(copyKey, jobId)).isFalse();
        verify(f.copyClient, never()).getResult(any());

        f.verificationService.retry(user.token, "user-1", jobId);

        IdVerificationRecord requeued = f.repository.get(jobId);
        assertThat(requeued.getStatus()).isEqualTo(VerificationStatus.RECEIVED);
        assertThat(requeued.getCopyCheckPendingSince()).isNull();
        verify(f.producer, times(2)).publish(eq(f.properties.getQueue().getStreamKey()), any(), eq(transactionId));
    }

    @Test
    void maxAttemptsAlsoEndsReconciliation() {
        f.properties.getCopyCheck().setMaxReconcileAttempts(1);
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);
        when(f.copyClient.getResult(transactionId)).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(CopyCheckUnresolvedException.class);
    }

    @Test
    void redeliveryWhileInProgressIsTreatedAsUnknownOutcome() {
        f.repository.transition(f.repository.get(jobId), VerificationStatus.COPY_CHECK_IN_PROGRESS, r -> { }).orElseThrow();
        when(f.copyClient.getResult(transactionId)).thenReturn(copyResponse(true, true, 0.99));

        f.copyCheckService.handle(jobId);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_PASSED);
        verify(f.copyClient, never()).analyze(any(), any());
    }

    @Test
    void definite4xxRejectsWithRetake() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(new ExternalSolutionException(
                ErrorCode.COPY_DETECTION_SOLUTION_ERROR, "COPY", 400, false, "bad image"));

        f.copyCheckService.handle(jobId);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_REJECTED);
        assertThat(record.getReasonCode()).isEqualTo(ReasonCode.COPY_CHECK_REQUEST_REJECTED);
    }

    @Test
    void finishedJobsAreIgnoredOnRedelivery() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, true, 0.95));
        f.copyCheckService.handle(jobId);

        f.copyCheckService.handle(jobId);

        verify(f.copyClient, times(1)).analyze(any(), any());
    }

    @Test
    void resultIsAppliedToLatestRecordWhenAnotherConsumerMarkedItPending() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenAnswer(invocation -> {
            IdVerificationRecord reclaimed = f.repository.get(jobId);
            f.repository.transition(reclaimed, VerificationStatus.COPY_CHECK_RESULT_PENDING, r -> { }).orElseThrow();
            return copyResponse(true, true, 0.95);
        });

        f.copyCheckService.handle(jobId);

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_PASSED);
    }

    @Test
    void abandonedPendingCheckIsFailedOnPoll() {
        when(f.copyClient.analyze(eq(transactionId), any())).thenThrow(timeout());
        assertThatThrownBy(() -> f.copyCheckService.handle(jobId)).isInstanceOf(RetainPendingException.class);

        f.clock.advance(Duration.ofMinutes(6));
        assertThat(f.verificationService.getStatus(user.token, "user-1", jobId).getStatus())
                .isEqualTo(VerificationStatus.COPY_CHECK_RESULT_PENDING);

        f.clock.advance(Duration.ofMinutes(2));
        assertThat(f.verificationService.getStatus(user.token, "user-1", jobId).getStatus())
                .isEqualTo(VerificationStatus.FAILED);
        assertThat(f.repository.get(jobId).getReasonCode()).isEqualTo(ReasonCode.COPY_CHECK_UNRESOLVED);
        assertThat(f.registry.contains(copyKey, jobId)).isFalse();
    }

    private static RetryableException timeout() {
        Request request = Request.create(Request.HttpMethod.POST, "http://copy", Collections.emptyMap(),
                "x".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8, null);
        return new RetryableException(-1, "Read timed out", Request.HttpMethod.POST, null, request);
    }

    private static ExternalSolutionException notFound() {
        return new ExternalSolutionException(ErrorCode.COPY_DETECTION_SOLUTION_ERROR, "COPY", 404, false, "no record");
    }
}
