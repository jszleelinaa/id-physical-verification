package com.idverify.verification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import com.idverify.exception.DuplicateTransactionException;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ForbiddenException;
import com.idverify.exception.InvalidRequestException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.exception.PayloadDecryptionException;
import com.idverify.exception.RedisQueueException;
import com.idverify.exception.UnauthorizedException;
import com.idverify.exception.VerificationNotFoundException;
import com.idverify.session.EncryptedPayload;
import com.idverify.support.VerificationFixture;
import com.idverify.support.VerificationFixture.WebUser;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.CopyCheckTask;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import com.idverify.verification.dto.IdVerificationSubmitRequest;
import com.idverify.verification.dto.IdVerificationSubmitResponse;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SubmitAndStatusTest {

    private final VerificationFixture f = new VerificationFixture();

    @Test
    void submitStoresImageAsReceivedAndQueuesCopyCheck() {
        WebUser user = f.newWebUser("user-1");
        IdVerificationSubmitRequest request = f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION);
        request.setTransactionId("TX-100");

        IdVerificationSubmitResponse response = f.verificationService.submit(user.token, "user-1", request);

        assertThat(response.getJobId()).startsWith("IDV-");
        assertThat(response.getStatus()).isEqualTo(VerificationStatus.RECEIVED);
        assertThat(response.getAcceptedAt()).isEqualTo(f.clock.instant());

        IdVerificationRecord record = f.repository.get(response.getJobId());
        assertThat(record.getUserId()).isEqualTo("user-1");
        assertThat(record.getSessionToken()).isEqualTo(user.token);
        assertThat(record.getTransactionId()).isEqualTo("TX-100");
        assertThat(record.getNextAction()).isEqualTo(NextAction.WAIT);

        EncryptedPayload stored = f.repository.findImage(response.getJobId()).orElseThrow();
        assertThat(stored.getIv()).isEqualTo(request.getEncryptedImage().getIv());
        assertThat(stored.getCipherText()).isEqualTo(request.getEncryptedImage().getCipherText());

        ArgumentCaptor<CopyCheckTask> task = ArgumentCaptor.forClass(CopyCheckTask.class);
        verify(f.producer).publish(eq(f.properties.getQueue().getStreamKey()), task.capture(), eq("TX-100"));
        assertThat(task.getValue().getJobId()).isEqualTo(response.getJobId());
    }

    @Test
    void submitRejectsMissingTokenOtherUserAndBadPayload() {
        WebUser user = f.newWebUser("user-1");

        assertThatThrownBy(() -> f.verificationService.submit(null, "user-1",
                f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION)))
                .isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> f.verificationService.submit(user.token, "intruder",
                f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION)))
                .isInstanceOf(ForbiddenException.class);

        IdVerificationSubmitRequest garbage = f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION);
        garbage.setEncryptedImage(new EncryptedPayload(garbage.getEncryptedImage().getIv(),
                Base64.getEncoder().encodeToString("not-gcm".getBytes())));
        assertThatThrownBy(() -> f.verificationService.submit(user.token, "user-1", garbage))
                .isInstanceOf(PayloadDecryptionException.class);

        f.properties.getPolicy().setMaxImageSizeBytes(4);
        assertThatThrownBy(() -> f.verificationService.submit(user.token, "user-1",
                f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION)))
                .isInstanceOf(InvalidRequestException.class)
                .extracting(ex -> ((InvalidRequestException) ex).getErrorCode())
                .isEqualTo(ErrorCode.IMAGE_SIZE_EXCEEDED);
    }

    @Test
    void clientTransactionIdCannotBeReusedAcrossJobs() {
        WebUser user = f.newWebUser("user-1");
        IdVerificationSubmitRequest first = f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION);
        first.setTransactionId("TX-DUP");
        f.verificationService.submit(user.token, "user-1", first);

        IdVerificationSubmitRequest second = f.submitRequest(user, IdCardType.RESIDENT_REGISTRATION);
        second.setTransactionId("TX-DUP");
        assertThatThrownBy(() -> f.verificationService.submit(user.token, "user-1", second))
                .isInstanceOf(DuplicateTransactionException.class);
    }

    @Test
    void publishFailureLeavesJobFailedAndRetryable() {
        WebUser user = f.newWebUser("user-1");
        doThrow(new RedisQueueException(ErrorCode.QUEUE_PUBLISH_FAILED, "down"))
                .when(f.producer).publish(anyString(), any(CopyCheckTask.class), anyString());

        assertThatThrownBy(() -> f.submit(user, IdCardType.RESIDENT_REGISTRATION))
                .isInstanceOf(RedisQueueException.class);

        String jobId = f.repository.jobIds().iterator().next();
        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.FAILED);
        assertThat(record.getNextAction()).isEqualTo(NextAction.RETRY);
        assertThat(f.repository.hasImage(jobId)).isTrue();
    }

    @Test
    void statusIsOwnerOnlyAndCarriesNoPlaintextPii() throws Exception {
        WebUser owner = f.newWebUser("user-1");
        WebUser other = f.newWebUser("user-2");
        String jobId = f.submit(owner, IdCardType.RESIDENT_REGISTRATION);

        assertThatThrownBy(() -> f.verificationService.getStatus(other.token, "user-2", jobId))
                .isInstanceOf(VerificationNotFoundException.class);
        assertThatThrownBy(() -> f.verificationService.getStatus(owner.token, "user-2", jobId))
                .isInstanceOf(ForbiddenException.class);

        IdVerificationStatusResponse status = f.verificationService.getStatus(owner.token, "user-1", jobId);
        assertThat(status.getStatus()).isEqualTo(VerificationStatus.RECEIVED);
        assertThat(status.getNextAction()).isEqualTo(NextAction.WAIT);
        assertThat(status.getEncryptedOcrResult()).isNull();
    }

    @Test
    void retryIsRejectedOutsideRetryableStates() {
        WebUser user = f.newWebUser("user-1");
        String jobId = f.submit(user, IdCardType.RESIDENT_REGISTRATION);

        assertThatThrownBy(() -> f.verificationService.retry(user.token, "user-1", jobId))
                .isInstanceOf(InvalidVerificationStateException.class);
    }

    @Test
    void staleAuthenticityCheckBecomesRetryableError() {
        WebUser user = f.newWebUser("user-1");
        String jobId = f.submit(user, IdCardType.RESIDENT_REGISTRATION);
        forceStatus(jobId, VerificationStatus.COPY_CHECK_IN_PROGRESS);
        forceStatus(jobId, VerificationStatus.COPY_CHECK_PASSED);
        forceStatus(jobId, VerificationStatus.OCR_IN_PROGRESS);
        forceStatus(jobId, VerificationStatus.OCR_COMPLETED);
        forceStatus(jobId, VerificationStatus.AUTHENTICITY_CHECK_IN_PROGRESS);

        f.clock.advance(f.properties.getPolicy().getInProgressStaleAfter().plusSeconds(1));
        IdVerificationStatusResponse status = f.verificationService.getStatus(user.token, "user-1", jobId);

        assertThat(status.getStatus()).isEqualTo(VerificationStatus.AUTHENTICITY_CHECK_ERROR);
        assertThat(status.getNextAction()).isEqualTo(NextAction.RETRY_CONFIRM);
        assertThat(status.getReasonCode()).isEqualTo(ReasonCode.AUTHENTICITY_CHECK_COMMUNICATION_ERROR);
    }

    private void forceStatus(String jobId, VerificationStatus status) {
        f.repository.transition(f.repository.get(jobId), status, r -> { }).orElseThrow();
    }
}
