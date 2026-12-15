package com.idverify.exception;

public class VerificationNotFoundException extends BaseException {

    public VerificationNotFoundException(String jobId) {
        super(ErrorCode.VERIFICATION_NOT_FOUND, "ID verification job not found: " + jobId);
    }
}
