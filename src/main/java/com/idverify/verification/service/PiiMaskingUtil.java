package com.idverify.verification.service;

public final class PiiMaskingUtil {

    private PiiMaskingUtil() {
    }

    /**
     * Masks Korean Resident Registration Number (e.g. 900101-1234567 -> 900101-1******).
     */
    public static String maskRrn(String rrn) {
        if (rrn == null || rrn.isBlank()) {
            return null;
        }
        String digits = rrn.replaceAll("[^0-9]", "");
        if (digits.length() < 7) {
            return "******-*******";
        }
        return digits.substring(0, 6) + "-" + digits.charAt(6) + "******";
    }

    /**
     * Masks Korean Driver's License Number (e.g. 11-12-123456-01 -> 11-12-******-01).
     */
    public static String maskDriverLicenseNumber(String licenseNumber) {
        if (licenseNumber == null || licenseNumber.isBlank()) {
            return null;
        }
        String[] parts = licenseNumber.split("-");
        if (parts.length == 4) {
            return parts[0] + "-" + parts[1] + "-******-" + parts[3];
        }
        String digits = licenseNumber.replaceAll("[^0-9A-Za-z]", "");
        if (digits.length() <= 4) {
            return "****";
        }
        return digits.substring(0, 4) + "******" + digits.substring(Math.max(4, digits.length() - 2));
    }
}
