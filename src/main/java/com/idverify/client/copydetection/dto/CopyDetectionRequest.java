package com.idverify.client.copydetection.dto;

public class CopyDetectionRequest {

    private String transactionId;
    private String idCardType;
    private String imageBase64;
    private String deviceInfo;

    public CopyDetectionRequest() {
    }

    public CopyDetectionRequest(String transactionId, String idCardType, String imageBase64, String deviceInfo) {
        this.transactionId = transactionId;
        this.idCardType = idCardType;
        this.imageBase64 = imageBase64;
        this.deviceInfo = deviceInfo;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public String getIdCardType() {
        return idCardType;
    }

    public void setIdCardType(String idCardType) {
        this.idCardType = idCardType;
    }

    public String getImageBase64() {
        return imageBase64;
    }

    public void setImageBase64(String imageBase64) {
        this.imageBase64 = imageBase64;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }
}
