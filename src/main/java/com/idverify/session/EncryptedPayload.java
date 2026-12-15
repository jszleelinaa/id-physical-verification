package com.idverify.session;

import javax.validation.constraints.NotBlank;

/**
 * AES-256-GCM payload exchanged with the web in both directions.
 * {@code iv} is a Base64 12-byte nonce; {@code cipherText} is Base64 ciphertext with the 128-bit tag appended.
 */
public class EncryptedPayload {

    @NotBlank
    private String iv;

    @NotBlank
    private String cipherText;

    public EncryptedPayload() {
    }

    public EncryptedPayload(String iv, String cipherText) {
        this.iv = iv;
        this.cipherText = cipherText;
    }

    public String getIv() {
        return iv;
    }

    public void setIv(String iv) {
        this.iv = iv;
    }

    public String getCipherText() {
        return cipherText;
    }

    public void setCipherText(String cipherText) {
        this.cipherText = cipherText;
    }
}
