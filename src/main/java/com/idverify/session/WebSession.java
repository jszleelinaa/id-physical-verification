package com.idverify.session;

import java.time.Instant;

/**
 * Persisted session entry. {@code encryptedSessionKey} is the D'Amo-encrypted Base64 AES key.
 */
public class WebSession {

    private String userId;
    private String encryptedSessionKey;
    private Instant createdAt;
    private Instant expiresAt;

    public WebSession() {
    }

    public WebSession(String userId, String encryptedSessionKey, Instant createdAt, Instant expiresAt) {
        this.userId = userId;
        this.encryptedSessionKey = encryptedSessionKey;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEncryptedSessionKey() {
        return encryptedSessionKey;
    }

    public void setEncryptedSessionKey(String encryptedSessionKey) {
        this.encryptedSessionKey = encryptedSessionKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }
}
