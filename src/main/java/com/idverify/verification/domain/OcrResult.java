package com.idverify.verification.domain;

public class OcrResult {

    private String detectedIdCardType;
    private String name;
    /** Encrypted via D'Amo before persisting to Redis. */
    private String encryptedRrn;
    private String maskedRrn;
    private String issueDate;
    /** Encrypted via D'Amo before persisting to Redis (Driver's License only). */
    private String encryptedDriverLicenseNumber;
    private String maskedDriverLicenseNumber;
    private String encryptedMaskedImage;
    private double confidenceScore;

    public String getDetectedIdCardType() {
        return detectedIdCardType;
    }

    public void setDetectedIdCardType(String detectedIdCardType) {
        this.detectedIdCardType = detectedIdCardType;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEncryptedRrn() {
        return encryptedRrn;
    }

    public void setEncryptedRrn(String encryptedRrn) {
        this.encryptedRrn = encryptedRrn;
    }

    public String getMaskedRrn() {
        return maskedRrn;
    }

    public void setMaskedRrn(String maskedRrn) {
        this.maskedRrn = maskedRrn;
    }

    public String getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(String issueDate) {
        this.issueDate = issueDate;
    }

    public String getEncryptedDriverLicenseNumber() {
        return encryptedDriverLicenseNumber;
    }

    public void setEncryptedDriverLicenseNumber(String encryptedDriverLicenseNumber) {
        this.encryptedDriverLicenseNumber = encryptedDriverLicenseNumber;
    }

    public String getMaskedDriverLicenseNumber() {
        return maskedDriverLicenseNumber;
    }

    public void setMaskedDriverLicenseNumber(String maskedDriverLicenseNumber) {
        this.maskedDriverLicenseNumber = maskedDriverLicenseNumber;
    }

    public String getEncryptedMaskedImage() {
        return encryptedMaskedImage;
    }

    public void setEncryptedMaskedImage(String encryptedMaskedImage) {
        this.encryptedMaskedImage = encryptedMaskedImage;
    }

    public double getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(double confidenceScore) {
        this.confidenceScore = confidenceScore;
    }
}
