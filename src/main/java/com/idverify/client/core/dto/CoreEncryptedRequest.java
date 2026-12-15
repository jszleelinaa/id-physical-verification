package com.idverify.client.core.dto;

public class CoreEncryptedRequest {

    private String transactionId;
    private String encryptedPayload;

    public CoreEncryptedRequest() {
    }

    public CoreEncryptedRequest(String transactionId, String encryptedPayload) {
        this.transactionId = transactionId;
        this.encryptedPayload = encryptedPayload;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public String getEncryptedPayload() {
        return encryptedPayload;
    }

    public void setEncryptedPayload(String encryptedPayload) {
        this.encryptedPayload = encryptedPayload;
    }
}
