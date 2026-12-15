package com.idverify.verification.dto;

import com.idverify.session.EncryptedPayload;
import com.idverify.verification.domain.IdVerificationRecord;
import com.idverify.verification.domain.NextAction;
import com.idverify.verification.domain.ReasonCode;
import com.idverify.verification.domain.VerificationStatus;
import java.time.Instant;

/**
 * Status view for the web. Never carries plaintext PII; {@code encryptedOcrResult} is session-key encrypted and
 * present only in {@link VerificationStatus#OCR_COMPLETED}.
 */
public class IdVerificationStatusResponse {

    private String jobId;
    private VerificationStatus status;
    private NextAction nextAction;
    private ReasonCode reasonCode;
    private String reasonMessage;
    private EncryptedPayload encryptedOcrResult;
    private Instant updatedAt;
    private Instant completedAt;

    public static IdVerificationStatusResponse from(IdVerificationRecord record, EncryptedPayload encryptedOcrResult) {
        IdVerificationStatusResponse response = new IdVerificationStatusResponse();
        response.jobId = record.getJobId();
        response.status = record.getStatus();
        response.nextAction = record.getNextAction();
        response.reasonCode = record.getReasonCode();
        response.reasonMessage = record.getReasonCode() != null ? record.getReasonCode().getDefaultMessage() : null;
        response.encryptedOcrResult = encryptedOcrResult;
        response.updatedAt = record.getUpdatedAt();
        response.completedAt = record.getCompletedAt();
        return response;
    }

    public String getJobId() {
        return jobId;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public NextAction getNextAction() {
        return nextAction;
    }

    public ReasonCode getReasonCode() {
        return reasonCode;
    }

    public String getReasonMessage() {
        return reasonMessage;
    }

    public EncryptedPayload getEncryptedOcrResult() {
        return encryptedOcrResult;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
