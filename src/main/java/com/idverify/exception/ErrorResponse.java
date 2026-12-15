package com.idverify.exception;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

public class ErrorResponse {

    private final Instant timestamp;
    private final int status;
    private final String code;
    private final String message;
    private final String path;
    private final List<FieldErrorDetail> fieldErrors;

    public ErrorResponse(
            Instant timestamp,
            int status,
            String code,
            String message,
            String path,
            List<FieldErrorDetail> fieldErrors) {
        this.timestamp = timestamp;
        this.status = status;
        this.code = code;
        this.message = message;
        this.path = path;
        this.fieldErrors = fieldErrors != null ? fieldErrors : Collections.emptyList();
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, String path) {
        return new ErrorResponse(
                Instant.now(),
                errorCode.getHttpStatus().value(),
                errorCode.getCode(),
                message != null ? message : errorCode.getMessage(),
                path,
                Collections.emptyList()
        );
    }

    public static ErrorResponse of(ErrorCode errorCode, String message, String path, List<FieldErrorDetail> fieldErrors) {
        return new ErrorResponse(
                Instant.now(),
                errorCode.getHttpStatus().value(),
                errorCode.getCode(),
                message != null ? message : errorCode.getMessage(),
                path,
                fieldErrors
        );
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public String getPath() {
        return path;
    }

    public List<FieldErrorDetail> getFieldErrors() {
        return fieldErrors;
    }

    public static class FieldErrorDetail {
        private final String field;
        private final String reason;

        public FieldErrorDetail(String field, String reason) {
            this.field = field;
            this.reason = reason;
        }

        public String getField() {
            return field;
        }

        public String getReason() {
            return reason;
        }
    }
}
