package com.idverify.client.ocr.dto;

public class OcrExtractRequest {

    private String transactionId;
    private String idCardType;
    private String imageBase64;
    private boolean maskSensitiveArea;

    public OcrExtractRequest() {
    }

    public OcrExtractRequest(String transactionId, String idCardType, String imageBase64, boolean maskSensitiveArea) {
        this.transactionId = transactionId;
        this.idCardType = idCardType;
        this.imageBase64 = imageBase64;
        this.maskSensitiveArea = maskSensitiveArea;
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

    public boolean isMaskSensitiveArea() {
        return maskSensitiveArea;
    }

    public void setMaskSensitiveArea(boolean maskSensitiveArea) {
        this.maskSensitiveArea = maskSensitiveArea;
    }
}
