package com.idverify.verification.domain;

public enum VerificationStatus {
    RECEIVED,
    COPY_CHECK_IN_PROGRESS,
    COPY_CHECK_RESULT_PENDING,
    COPY_CHECK_REJECTED,
    COPY_CHECK_PASSED,
    OCR_IN_PROGRESS,
    OCR_FAILED,
    OCR_COMPLETED,
    AUTHENTICITY_CHECK_IN_PROGRESS,
    AUTHENTICITY_CHECK_ERROR,
    AUTH_FAILED,
    REGISTRATION_IN_PROGRESS,
    REGISTRATION_PENDING,
    REGISTRATION_FAILED,
    REGISTRATION_UNRESOLVED,
    AUTH_SUCCEEDED,
    FAILED;

    public boolean isTerminal() {
        return StateTransitions.allowedFrom(this).isEmpty();
    }
}
