package com.idverify.exception;

public class InvalidRequestException extends BaseException {

    public InvalidRequestException(ErrorCode errorCode, String detailMessage) {
        super(errorCode, detailMessage);
    }

    public InvalidRequestException(String detailMessage) {
        super(ErrorCode.INVALID_REQUEST, detailMessage);
    }
}
