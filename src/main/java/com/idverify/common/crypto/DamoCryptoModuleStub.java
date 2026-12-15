package com.idverify.common.crypto;

import com.idverify.exception.CryptoException;
import com.idverify.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Placeholder stub used when no production D'Amo module bean is provided.
 * Registered conditionally via {@link DamoCryptoConfig}.
 */
public class DamoCryptoModuleStub implements DamoCryptoModule {

    private static final String STUB_PREFIX = "DAMO_STUB:";

    @Override
    public String encrypt(String plainText) {
        if (plainText == null) {
            return null;
        }
        try {
            return STUB_PREFIX + Base64.getEncoder().encodeToString(plainText.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new CryptoException(ErrorCode.CRYPTO_ENCRYPT_FAILED, "D'Amo stub encryption failed.", ex);
        }
    }

    @Override
    public String decrypt(String cipherText) {
        if (cipherText == null) {
            return null;
        }
        try {
            String encoded = cipherText.startsWith(STUB_PREFIX)
                    ? cipherText.substring(STUB_PREFIX.length())
                    : cipherText;
            return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "D'Amo stub decryption failed.", ex);
        }
    }

    @Override
    public byte[] encryptBytes(byte[] plainBytes) {
        if (plainBytes == null) {
            return null;
        }
        return Base64.getEncoder().encode(plainBytes);
    }

    @Override
    public byte[] decryptBytes(byte[] cipherBytes) {
        if (cipherBytes == null) {
            return null;
        }
        try {
            return Base64.getDecoder().decode(cipherBytes);
        } catch (Exception ex) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "D'Amo stub byte decryption failed.", ex);
        }
    }
}
