package com.idverify.session.dto;

import java.time.Instant;

public class SessionIssueResponse {

    private final String token;
    private final String encryptedSessionKey;
    private final Instant expiresAt;

    public SessionIssueResponse(String token, String encryptedSessionKey, Instant expiresAt) {
        this.token = token;
        this.encryptedSessionKey = encryptedSessionKey;
        this.expiresAt = expiresAt;
    }

    public String getToken() {
        return token;
    }

    public String getEncryptedSessionKey() {
        return encryptedSessionKey;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
