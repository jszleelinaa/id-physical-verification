package com.idverify.verification.dto;

import com.idverify.verification.domain.VerificationStatus;
import java.time.Instant;

public class IdVerificationSubmitResponse {

    private final String jobId;
    private final VerificationStatus status;
    private final Instant acceptedAt;

    public IdVerificationSubmitResponse(String jobId, VerificationStatus status, Instant acceptedAt) {
        this.jobId = jobId;
        this.status = status;
        this.acceptedAt = acceptedAt;
    }

    public String getJobId() {
        return jobId;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public Instant getAcceptedAt() {
        return acceptedAt;
    }
}
