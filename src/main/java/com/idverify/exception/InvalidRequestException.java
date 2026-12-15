package com.idverify.exception;

import java.util.Collections;
import java.util.List;

public class InvalidRequestException extends BaseException {

    private final List<ErrorResponse.FieldErrorDetail> fieldErrors;

    public InvalidRequestException(ErrorCode errorCode, String detailMessage) {
        super(errorCode, detailMessage);
        this.fieldErrors = Collections.emptyList();
    }

    public InvalidRequestException(String detailMessage) {
        this(ErrorCode.INVALID_REQUEST, detailMessage);
    }

    public InvalidRequestException(String detailMessage, List<ErrorResponse.FieldErrorDetail> fieldErrors) {
        super(ErrorCode.INVALID_REQUEST, detailMessage);
        this.fieldErrors = fieldErrors != null ? fieldErrors : Collections.emptyList();
    }

    public List<ErrorResponse.FieldErrorDetail> getFieldErrors() {
        return fieldErrors;
    }
}
