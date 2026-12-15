package com.idverify.client.ocr.dto;

/**
 * Wire request to the OCR solution. {@code encryptedPayload} is an {@link OcrRequestPayload} encrypted with
 * {@link com.idverify.client.ocr.OcrMessageCipher}.
 */
public class OcrExtractRequest {

    private String transactionId;
    private String idCardType;
    private String encryptedPayload;

    public OcrExtractRequest() {
    }

    public OcrExtractRequest(String transactionId, String idCardType, String encryptedPayload) {
        this.transactionId = transactionId;
        this.idCardType = idCardType;
        this.encryptedPayload = encryptedPayload;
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

    public String getEncryptedPayload() {
        return encryptedPayload;
    }

    public void setEncryptedPayload(String encryptedPayload) {
        this.encryptedPayload = encryptedPayload;
    }
}
