package com.idverify.verification.domain;

public enum SpoofType {
    NONE,
    PRINT_COPY,
    SCREEN_CAPTURE,
    PHOTO_COPY,
    TAMPERED,
    UNKNOWN;

    public static SpoofType fromRaw(String raw) {
        if (raw == null || raw.isBlank()) {
            return NONE;
        }
        try {
            return SpoofType.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return UNKNOWN;
        }
    }
}
