package com.idverify.session;

import com.idverify.exception.CryptoException;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.PayloadDecryptionException;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM cipher for payloads protected with a web session key (12-byte IV, 128-bit tag).
 */
@Component
public class SessionCipher {

    public static final int KEY_LENGTH_BYTES = 32;
    public static final int IV_LENGTH_BYTES = 12;
    public static final int TAG_LENGTH_BITS = 128;

    private static final String TRANSFORMATION = "AES/GCM/NoPadding";

    private final SecureRandom secureRandom = new SecureRandom();

    public byte[] generateKey() {
        byte[] key = new byte[KEY_LENGTH_BYTES];
        secureRandom.nextBytes(key);
        return key;
    }

    public EncryptedPayload encrypt(byte[] key, byte[] plain) {
        validateKey(key);
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        try {
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] cipherText = cipher.doFinal(plain);
            Base64.Encoder encoder = Base64.getEncoder();
            return new EncryptedPayload(encoder.encodeToString(iv), encoder.encodeToString(cipherText));
        } catch (GeneralSecurityException ex) {
            throw new CryptoException(ErrorCode.CRYPTO_ENCRYPT_FAILED, "Session payload encryption failed.", ex);
        }
    }

    public byte[] decrypt(byte[] key, EncryptedPayload payload) {
        validateKey(key);
        if (payload == null || payload.getIv() == null || payload.getCipherText() == null) {
            throw new PayloadDecryptionException("Encrypted payload is incomplete.", null);
        }
        try {
            Base64.Decoder decoder = Base64.getDecoder();
            byte[] iv = decoder.decode(payload.getIv());
            if (iv.length != IV_LENGTH_BYTES) {
                throw new PayloadDecryptionException("IV must be " + IV_LENGTH_BYTES + " bytes.", null);
            }
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            return cipher.doFinal(decoder.decode(payload.getCipherText()));
        } catch (IllegalArgumentException | GeneralSecurityException ex) {
            throw new PayloadDecryptionException("Encrypted payload failed integrity verification.", ex);
        }
    }

    private void validateKey(byte[] key) {
        if (key == null || key.length != KEY_LENGTH_BYTES) {
            throw new CryptoException(ErrorCode.CRYPTO_DECRYPT_FAILED, "Session key must be 256 bits.");
        }
    }
}
