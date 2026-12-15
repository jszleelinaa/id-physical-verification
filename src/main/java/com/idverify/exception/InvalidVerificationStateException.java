package com.idverify.exception;

public class InvalidVerificationStateException extends BaseException {

    public InvalidVerificationStateException(String detailMessage) {
        super(ErrorCode.INVALID_VERIFICATION_STATE, detailMessage);
    }
}
