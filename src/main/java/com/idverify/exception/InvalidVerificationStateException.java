package com.idverify.exception;

public class InvalidVerificationStateException extends BaseException {

    public InvalidVerificationStateException(String detailMessage) {
        super(ErrorCode.INVALID_VERIFICATION_STATE, detailMessage);
    }

    public InvalidVerificationStateException(String jobId, String currentStatus, String operation) {
        super(ErrorCode.INVALID_VERIFICATION_STATE,
                "Operation '" + operation + "' is not allowed for job " + jobId + " in status " + currentStatus + ".");
    }
}
