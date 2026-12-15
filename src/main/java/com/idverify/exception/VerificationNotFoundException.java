package com.idverify.exception;

public class VerificationNotFoundException extends BaseException {

    public VerificationNotFoundException(String verificationId) {
        super(ErrorCode.VERIFICATION_NOT_FOUND,
                "ID verification record not found for verificationId: " + verificationId);
    }
}
