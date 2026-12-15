package com.idverify.exception;

import org.springframework.http.HttpStatus;

public enum ErrorCode {

    // Common / Validation
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "COMMON_400", "Invalid request parameters."),
    INVALID_IMAGE_FORMAT(HttpStatus.BAD_REQUEST, "IDV_400_IMAGE", "Invalid or unsupported ID card image format."),
    IMAGE_SIZE_EXCEEDED(HttpStatus.BAD_REQUEST, "IDV_400_IMAGE_SIZE", "ID card image exceeds maximum allowed size."),
    UNSUPPORTED_ID_CARD_TYPE(HttpStatus.BAD_REQUEST, "IDV_400_CARD_TYPE", "Unsupported ID card type."),

    // Authentication / Session
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "AUTH_401", "User authentication is required."),
    SESSION_INVALID(HttpStatus.UNAUTHORIZED, "SESSION_401", "Session token is missing, invalid, or expired."),
    SESSION_USER_MISMATCH(HttpStatus.FORBIDDEN, "SESSION_403", "Session does not belong to the authenticated user."),
    INVALID_WEB_PUBLIC_KEY(HttpStatus.BAD_REQUEST, "SESSION_400_KEY", "Web public key is invalid or too weak."),
    PAYLOAD_DECRYPT_FAILED(HttpStatus.BAD_REQUEST, "SESSION_400_PAYLOAD", "Encrypted payload could not be decrypted."),

    // Domain
    VERIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "IDV_404", "ID verification record not found or expired."),
    INVALID_VERIFICATION_STATE(HttpStatus.CONFLICT, "IDV_409_STATE", "Operation is not allowed in the current verification state."),
    DUPLICATE_TRANSACTION_ID(HttpStatus.CONFLICT, "IDV_409_TX", "Transaction id is already in use."),

    // Crypto (D'Amo)
    CRYPTO_ENCRYPT_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "CRYPTO_500_ENC", "Failed to encrypt sensitive data."),
    CRYPTO_DECRYPT_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "CRYPTO_500_DEC", "Failed to decrypt sensitive data."),

    // External Solutions (OCR / Copy Detection)
    OCR_SOLUTION_ERROR(HttpStatus.BAD_GATEWAY, "EXT_502_OCR", "OCR solution call failed."),
    COPY_DETECTION_SOLUTION_ERROR(HttpStatus.BAD_GATEWAY, "EXT_502_COPY", "Copy detection solution call failed."),
    EXTERNAL_SOLUTION_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "EXT_504", "External solution request timed out."),
    CORE_SYSTEM_ERROR(HttpStatus.BAD_GATEWAY, "EXT_502_CORE", "Core system call failed."),

    // Redis Stream Queue
    QUEUE_PUBLISH_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "QUEUE_500_PUB", "Failed to publish message to Redis Stream."),
    QUEUE_CONSUME_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "QUEUE_500_CONSUME", "Failed to process message from Redis Stream."),
    QUEUE_SERIALIZATION_FAILED(HttpStatus.INTERNAL_SERVER_ERROR, "QUEUE_500_SERDE", "Failed to serialize or deserialize queue message."),

    // Fallback
    INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "COMMON_500", "Unexpected internal server error.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;

    ErrorCode(HttpStatus httpStatus, String code, String message) {
        this.httpStatus = httpStatus;
        this.code = code;
        this.message = message;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    public String getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
