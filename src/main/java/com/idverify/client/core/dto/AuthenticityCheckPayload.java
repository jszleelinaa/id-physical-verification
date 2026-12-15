package com.idverify.client.core.dto;

/**
 * Plaintext authenticity-check body before D'Amo encryption. Contains PII: never log.
 */
public class AuthenticityCheckPayload {

    private String idCardType;
    private String name;
    private String residentRegistrationNumber;
    private String issueDate;
    private String driverLicenseNumber;

    public AuthenticityCheckPayload() {
    }

    public AuthenticityCheckPayload(
            String idCardType,
            String name,
            String residentRegistrationNumber,
            String issueDate,
            String driverLicenseNumber) {
        this.idCardType = idCardType;
        this.name = name;
        this.residentRegistrationNumber = residentRegistrationNumber;
        this.issueDate = issueDate;
        this.driverLicenseNumber = driverLicenseNumber;
    }

    public String getIdCardType() {
        return idCardType;
    }

    public void setIdCardType(String idCardType) {
        this.idCardType = idCardType;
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
}
