package com.idverify.exception;

public class RedisQueueException extends BaseException {

    public RedisQueueException(ErrorCode errorCode, String detailMessage) {
        super(errorCode, detailMessage);
    }

    public RedisQueueException(ErrorCode errorCode, String detailMessage, Throwable cause) {
        super(errorCode, detailMessage, cause);
    }
}
