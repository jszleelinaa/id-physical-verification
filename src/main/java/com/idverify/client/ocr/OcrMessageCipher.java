package com.idverify.client.ocr;

/**
 * Port for the OCR solution's message-level encryption spec. The vendor-specific implementation
 * is provided outside this module.
 */
public interface OcrMessageCipher {

    String encrypt(String plainText);

    String decrypt(String cipherText);
}
