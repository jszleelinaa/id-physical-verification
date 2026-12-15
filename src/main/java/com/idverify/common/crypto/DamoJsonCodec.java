package com.idverify.common.crypto;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.CryptoException;
import com.idverify.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * Serializes objects to JSON and protects them with D'Amo (and the reverse).
 */
@Component
public class DamoJsonCodec {

    private final DamoCryptoModule damoCryptoModule;
    private final ObjectMapper objectMapper;

    public DamoJsonCodec(DamoCryptoModule damoCryptoModule, ObjectMapper objectMapper) {
        this.damoCryptoModule = damoCryptoModule;
        this.objectMapper = objectMapper;
    }

    public String encrypt(Object value) {
        try {
            return damoCryptoModule.encrypt(objectMapper.writeValueAsString(value));
        } catch (JsonProcessingException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_ENCRYPT_FAILED, "Failed to serialize value for D'Amo encryption.", ex);
        }
    }

    public <T> T decrypt(String cipherText, Class<T> type) {
        if (cipherText == null) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "D'Amo cipher text is missing.");
        }
        try {
            return objectMapper.readValue(damoCryptoModule.decrypt(cipherText), type);
        } catch (JsonProcessingException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "Failed to parse D'Amo decrypted JSON.", ex);
        }
    }
}
