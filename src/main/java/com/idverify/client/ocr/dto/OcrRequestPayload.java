package com.idverify.client.ocr.dto;

/**
 * Plaintext OCR request body before message-level encryption.
 */
public class OcrRequestPayload {

    private String imageBase64;

    public OcrRequestPayload() {
    }

    public OcrRequestPayload(String imageBase64) {
        this.imageBase64 = imageBase64;
    }

    public String getImageBase64() {
        return imageBase64;
    }

    public void setImageBase64(String imageBase64) {
        this.imageBase64 = imageBase64;
    }
}
