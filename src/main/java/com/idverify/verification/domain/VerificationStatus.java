package com.idverify.verification.domain;

public enum VerificationStatus {
    PENDING,
    PROCESSING,
    OCR_COMPLETED,
    COPY_CHECK_COMPLETED,
    VERIFIED,
    REJECTED,
    FAILED;

    public boolean isTerminal() {
        return this == VERIFIED || this == REJECTED || this == FAILED;
    }
}
