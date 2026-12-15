package com.idverify.verification.domain;

/**
 * Identity values extracted by OCR or confirmed by the user. Contains PII: only ever stored D'Amo-encrypted
 * and only ever sent to the web session-key-encrypted. Never log.
 */
public class IdentityFields {

    private String name;
    private String residentRegistrationNumber;
    private String issueDate;
    private String driverLicenseNumber;

    public IdentityFields() {
    }

    public IdentityFields(String name, String residentRegistrationNumber, String issueDate, String driverLicenseNumber) {
        this.name = name;
        this.residentRegistrationNumber = residentRegistrationNumber;
        this.issueDate = issueDate;
        this.driverLicenseNumber = driverLicenseNumber;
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

    @Override
    public String toString() {
        return "IdentityFields[masked]";
    }
}
