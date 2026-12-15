package com.idverify.exception;

public class CryptoException extends BaseException {

    public CryptoException(ErrorCode errorCode, String detailMessage, Throwable cause) {
        super(errorCode, detailMessage, cause);
    }

    public CryptoException(ErrorCode errorCode, String detailMessage) {
        super(errorCode, detailMessage);
    }
}
