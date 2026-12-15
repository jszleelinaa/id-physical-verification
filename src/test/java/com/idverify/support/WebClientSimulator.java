package com.idverify.support;

import com.idverify.session.EncryptedPayload;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.MGF1ParameterSpec;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;

/**
 * Plays the web side of the session protocol with plain JCE so tests do not reuse production crypto code.
 */
public class WebClientSimulator {

    private final KeyPair keyPair;
    private byte[] sessionKey;

    public WebClientSimulator(int rsaBits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(rsaBits);
            this.keyPair = generator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(keyPair.getPublic().getEncoded());
    }

    public void acceptWrappedSessionKey(String encryptedSessionKey) {
        try {
            Cipher cipher = Cipher.getInstance("RSA/ECB/OAEPPadding");
            cipher.init(Cipher.DECRYPT_MODE, keyPair.getPrivate(), new OAEPParameterSpec(
                    "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT));
            this.sessionKey = cipher.doFinal(Base64.getDecoder().decode(encryptedSessionKey));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public byte[] sessionKey() {
        return sessionKey.clone();
    }

    public EncryptedPayload encrypt(byte[] plain) {
        try {
            byte[] iv = new byte[12];
            new java.security.SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(sessionKey, "AES"), new GCMParameterSpec(128, iv));
            return new EncryptedPayload(Base64.getEncoder().encodeToString(iv),
                    Base64.getEncoder().encodeToString(cipher.doFinal(plain)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public EncryptedPayload encrypt(String plain) {
        return encrypt(plain.getBytes(StandardCharsets.UTF_8));
    }

    public byte[] decrypt(EncryptedPayload payload) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(sessionKey, "AES"),
                    new GCMParameterSpec(128, Base64.getDecoder().decode(payload.getIv())));
            return cipher.doFinal(Base64.getDecoder().decode(payload.getCipherText()));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    public String decryptToString(EncryptedPayload payload) {
        return new String(decrypt(payload), StandardCharsets.UTF_8);
    }
}
