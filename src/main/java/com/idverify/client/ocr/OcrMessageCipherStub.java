package com.idverify.client.ocr;

import com.idverify.exception.CryptoException;
import com.idverify.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Non-secure placeholder: "OCR_STUB:" + Base64(plain). Only for local runs and tests.
 */
public class OcrMessageCipherStub implements OcrMessageCipher {

    static final String PREFIX = "OCR_STUB:";

    @Override
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        return PREFIX + Base64.getEncoder().encodeToString(plainText.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String decrypt(String cipherText) {
        if (cipherText == null || !cipherText.startsWith(PREFIX)) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "OCR message is not in stub format.");
        }
        try {
            return new String(Base64.getDecoder().decode(cipherText.substring(PREFIX.length())), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "OCR message is not valid Base64.", ex);
        }
    }
}
