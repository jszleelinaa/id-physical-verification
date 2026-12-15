package com.idverify.exception;

public class PayloadDecryptionException extends BaseException {

    public PayloadDecryptionException(String detailMessage, Throwable cause) {
        super(ErrorCode.PAYLOAD_DECRYPT_FAILED, detailMessage, cause);
    }
}
