package com.idverify.client.ocr.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * Wire response from the OCR solution. On success ({@link #SUCCESS_CODE}) {@code encryptedPayload} carries an
 * {@link OcrResultPayload} encrypted with {@link com.idverify.client.ocr.OcrMessageCipher}.
 */
public class OcrExtractResponse {

    public static final String SUCCESS_CODE = "0000";

    private String resultCode;
    private String resultMessage;
    private String encryptedPayload;

    public OcrExtractResponse() {
    }

    public OcrExtractResponse(String resultCode, String resultMessage, String encryptedPayload) {
        this.resultCode = resultCode;
        this.resultMessage = resultMessage;
        this.encryptedPayload = encryptedPayload;
    }

    @JsonIgnore
    public boolean isSuccess() {
        return SUCCESS_CODE.equals(resultCode);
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

    public String getEncryptedPayload() {
        return encryptedPayload;
    }

    public void setEncryptedPayload(String encryptedPayload) {
        this.encryptedPayload = encryptedPayload;
    }
}
