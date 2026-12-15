package com.idverify.client.ocr.dto;

/**
 * Plaintext OCR extraction result after message-level decryption. Contains PII: never log.
 */
public class OcrResultPayload {

    private String detectedIdCardType;
    private String name;
    private String residentRegistrationNumber;
    private String issueDate;
    private String driverLicenseNumber;
    private Double confidenceScore;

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

    public String getResidentRegistrationNumber() {
        return residentRegistrationNumber;
    }

    public void setResidentRegistrationNumber(String residentRegistrationNumber) {
        this.residentRegistrationNumber = residentRegistrationNumber;
    }

    public String getIssueDate() {
        return issueDate;
    }

    public void setIssueDate(String issueDate) {
        this.issueDate = issueDate;
    }

    public String getDriverLicenseNumber() {
        return driverLicenseNumber;
    }

    public void setDriverLicenseNumber(String driverLicenseNumber) {
        this.driverLicenseNumber = driverLicenseNumber;
    }

    public Double getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(Double confidenceScore) {
        this.confidenceScore = confidenceScore;
    }
}
