package com.idverify.verification.domain;

public enum RejectReasonCode {
    OCR_EXTRACTION_FAILED("OCR extraction failed."),
    OCR_LOW_CONFIDENCE("OCR recognition confidence is below threshold."),
    OCR_REQUIRED_FIELD_MISSING("Required ID card field could not be recognized."),
    ID_CARD_TYPE_MISMATCH("Detected ID card type does not match requested type."),
    COPY_DETECTION_FAILED("Copy detection analysis failed."),
    SUSPECTED_COPY_OR_SPOOF("Submitted ID card appears to be a copy or spoofed image."),
    REAL_SCORE_BELOW_THRESHOLD("Physical authenticity score is below required threshold."),
    IMAGE_EXPIRED("Temporary ID image expired before processing completed."),
    SYSTEM_PROCESSING_ERROR("System error occurred while processing verification.");

    private final String defaultMessage;

    RejectReasonCode(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
