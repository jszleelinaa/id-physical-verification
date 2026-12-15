package com.idverify.verification.dto;

import com.idverify.verification.domain.VerificationStatus;
import java.time.Instant;

public class IdVerificationSubmitResponse {

    private final String verificationId;
    private final String transactionId;
    private final VerificationStatus status;
    private final String queuedRecordId;
    private final Instant requestedAt;

    public IdVerificationSubmitResponse(
            String verificationId,
            String transactionId,
            VerificationStatus status,
            String queuedRecordId,
            Instant requestedAt) {
        this.verificationId = verificationId;
        this.transactionId = transactionId;
        this.status = status;
        this.queuedRecordId = queuedRecordId;
        this.requestedAt = requestedAt;
    }

    public String getVerificationId() {
        return verificationId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public String getQueuedRecordId() {
        return queuedRecordId;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }
}
