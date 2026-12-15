package com.idverify.verification.service;

import static com.idverify.support.VerificationFixture.copyResponse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.idverify.client.ocr.dto.OcrExtractRequest;
import com.idverify.client.ocr.dto.OcrExtractResponse;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.ExternalSolutionException;
import com.idverify.exception.InvalidVerificationStateException;
import com.idverify.support.VerificationFixture;
import com.idverify.support.VerificationFixture.WebUser;
import com.idverify.verification.domain.IdCardType;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import com.idverify.verification.dto.IdVerificationStatusResponse;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OcrFlowTest {

    private final VerificationFixture f = new VerificationFixture();

    @Test
    void pollStartsOcrAsynchronouslyOnceAndReturnsEncryptedResultWhenDone() throws Exception {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("RESIDENT_REGISTRATION", 0.93, null));

        IdVerificationStatusResponse first = poll(user, jobId);
        assertThat(first.getStatus()).isEqualTo(VerificationStatus.OCR_IN_PROGRESS);
        assertThat(first.getNextAction()).isEqualTo(NextAction.WAIT);
        assertThat(f.executor.pending()).isEqualTo(1);
        assertThat(f.lockManager.isLocked(OcrService.LOCK_PURPOSE, jobId)).isTrue();

        poll(user, jobId);
        assertThat(f.executor.pending()).isEqualTo(1);

        f.executor.runAll();
        assertThat(f.lockManager.isLocked(OcrService.LOCK_PURPOSE, jobId)).isFalse();

        ArgumentCaptor<OcrExtractRequest> request = ArgumentCaptor.forClass(OcrExtractRequest.class);
        verify(f.ocrClient, times(1)).extract(request.capture());
        assertThat(request.getValue().getEncryptedPayload()).startsWith("OCR_STUB:");
        JsonNode ocrPayload = f.objectMapper.readTree(f.ocrCipher.decrypt(request.getValue().getEncryptedPayload()));
        assertThat(Base64.getDecoder().decode(ocrPayload.get("imageBase64").asText())).isEqualTo(VerificationFixture.IMAGE);

        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
        assertThat(record.getEncryptedOcrFields()).startsWith("DAMO_STUB:");
        assertThat(f.repository.rawJson(jobId)).doesNotContain("9001011234567").doesNotContain("홍길동");
        assertThat(f.repository.hasImage(jobId)).isFalse();

        IdVerificationStatusResponse done = poll(user, jobId);
        assertThat(done.getNextAction()).isEqualTo(NextAction.CONFIRM_INPUT);
        JsonNode fields = f.objectMapper.readTree(user.web.decrypt(done.getEncryptedOcrResult()));
        assertThat(fields.get("name").asText()).isEqualTo("홍길동");
        assertThat(fields.get("residentRegistrationNumber").asText()).isEqualTo("9001011234567");
        assertThat(f.objectMapper.writeValueAsString(done)).doesNotContain("9001011234567").doesNotContain("홍길동");
    }

    @Test
    void extractionFailureAsksForRetakeAndDropsImage() {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(new OcrExtractResponse("E100", "unreadable", null));

        runOcr(user, jobId);

        assertFailed(jobId, NextAction.RETAKE, ReasonCode.OCR_EXTRACTION_FAILED);
        assertThat(f.repository.hasImage(jobId)).isFalse();
        assertThatThrownBy(() -> f.verificationService.retry(user.token, "user-1", jobId))
                .isInstanceOf(InvalidVerificationStateException.class);
    }

    @Test
    void lowConfidenceTypeMismatchAndMissingFieldsAskForRetake() {
        WebUser user = f.newWebUser("user-1");

        String lowConfidence = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("RESIDENT_REGISTRATION", 0.40, null));
        runOcr(user, lowConfidence);
        assertFailed(lowConfidence, NextAction.RETAKE, ReasonCode.OCR_LOW_CONFIDENCE);

        String mismatch = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("DRIVER_LICENSE", 0.95, "111234567801"));
        runOcr(user, mismatch);
        assertFailed(mismatch, NextAction.RETAKE, ReasonCode.ID_CARD_TYPE_MISMATCH);

        String missingLicense = passedCopyCheck(user, IdCardType.DRIVER_LICENSE);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("DRIVER_LICENSE", 0.95, null));
        runOcr(user, missingLicense);
        assertFailed(missingLicense, NextAction.RETAKE, ReasonCode.OCR_REQUIRED_FIELD_MISSING);
    }

    @Test
    void communicationFailureAsksForRetryAndRetryReRunsOcr() {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any()))
                .thenThrow(new ExternalSolutionException(ErrorCode.OCR_SOLUTION_ERROR, "OCR", 503, true, "down"))
                .thenReturn(f.ocrSuccess("RESIDENT_REGISTRATION", 0.93, null));

        runOcr(user, jobId);
        assertFailed(jobId, NextAction.RETRY, ReasonCode.OCR_COMMUNICATION_ERROR);
        assertThat(f.repository.hasImage(jobId)).isTrue();

        assertThat(poll(user, jobId).getStatus()).isEqualTo(VerificationStatus.OCR_FAILED);
        assertThat(f.executor.pending()).isZero();

        assertThat(f.verificationService.retry(user.token, "user-1", jobId).getStatus())
                .isEqualTo(VerificationStatus.OCR_IN_PROGRESS);
        f.executor.runAll();

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
        assertThat(f.repository.get(jobId).getOcrAttempts()).isEqualTo(2);
    }

    @Test
    void undecryptableResponseAsksForRetry() {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(new OcrExtractResponse("0000", "OK", "garbage"));

        runOcr(user, jobId);

        assertFailed(jobId, NextAction.RETRY, ReasonCode.OCR_COMMUNICATION_ERROR);
    }

    @Test
    void staleInProgressIsReTriggeredOnlyAfterLockExpiry() {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("RESIDENT_REGISTRATION", 0.93, null));

        poll(user, jobId);
        f.executor.discardAll();

        poll(user, jobId);
        assertThat(f.executor.pending()).isZero();

        f.lockManager.expire(OcrService.LOCK_PURPOSE, jobId);
        poll(user, jobId);
        assertThat(f.executor.pending()).isZero();

        f.clock.advance(f.properties.getLock().getOcrTtl().plusSeconds(1));
        assertThat(poll(user, jobId).getStatus()).isEqualTo(VerificationStatus.OCR_IN_PROGRESS);
        assertThat(f.executor.pending()).isEqualTo(1);
        f.executor.runAll();

        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
        verify(f.ocrClient, times(1)).extract(any());
    }

    @Test
    void supersededQueuedRunIsSkipped() {
        WebUser user = f.newWebUser("user-1");
        String jobId = passedCopyCheck(user, IdCardType.RESIDENT_REGISTRATION);
        when(f.ocrClient.extract(any())).thenReturn(f.ocrSuccess("RESIDENT_REGISTRATION", 0.93, null));

        poll(user, jobId);
        f.lockManager.expire(OcrService.LOCK_PURPOSE, jobId);
        f.clock.advance(f.properties.getLock().getOcrTtl().plusSeconds(1));
        poll(user, jobId);
        assertThat(f.executor.pending()).isEqualTo(2);

        f.executor.runAll();

        verify(f.ocrClient, times(1)).extract(any());
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.OCR_COMPLETED);
    }

    private String passedCopyCheck(WebUser user, IdCardType type) {
        String jobId = f.submit(user, type);
        String transactionId = f.repository.get(jobId).getTransactionId();
        when(f.copyClient.analyze(eq(transactionId), any())).thenReturn(copyResponse(true, true, 0.95));
        f.copyCheckService.handle(jobId);
        assertThat(f.repository.get(jobId).getStatus()).isEqualTo(VerificationStatus.COPY_CHECK_PASSED);
        return jobId;
    }

    private void runOcr(WebUser user, String jobId) {
        poll(user, jobId);
        f.executor.runAll();
    }

    private IdVerificationStatusResponse poll(WebUser user, String jobId) {
        return f.verificationService.getStatus(user.token, user.userId, jobId);
    }

    private void assertFailed(String jobId, NextAction nextAction, ReasonCode reason) {
        IdVerificationRecord record = f.repository.get(jobId);
        assertThat(record.getStatus()).isEqualTo(VerificationStatus.OCR_FAILED);
        assertThat(record.getNextAction()).isEqualTo(nextAction);
        assertThat(record.getReasonCode()).isEqualTo(reason);
    }
}
