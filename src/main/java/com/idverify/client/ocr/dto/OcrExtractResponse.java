package com.idverify.client.ocr.dto;

public class OcrExtractResponse {

    private boolean success;
    private String resultCode;
    private String resultMessage;
    private String detectedIdCardType;
    private String name;
    private String residentRegistrationNumber;
    private String issueDate;
    private String driverLicenseNumber;
    private String maskedImageBase64;
    private double confidenceScore;

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getResultCode() {
        return resultCode;
    }

    public void setResultCode(String resultCode) {
        this.resultCode = resultCode;
    }

    public String getResultMessage() {
        return resultMessage;
    }

    public void setResultMessage(String resultMessage) {
        this.resultMessage = resultMessage;
    }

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

    public String getMaskedImageBase64() {
        return maskedImageBase64;
    }

    public void setMaskedImageBase64(String maskedImageBase64) {
        this.maskedImageBase64 = maskedImageBase64;
    }

    public double getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(double confidenceScore) {
        this.confidenceScore = confidenceScore;
    }
}
