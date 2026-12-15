package com.idverify.session;

/**
 * A resolved, unexpired session with its decrypted key. Never serialize or log this object.
 */
public final class ActiveSession {

    private final String token;
    private final String userId;
    private final byte[] sessionKey;

    public ActiveSession(String token, String userId, byte[] sessionKey) {
        this.token = token;
        this.userId = userId;
        this.sessionKey = sessionKey.clone();
    }

    public String getToken() {
        return token;
    }

    public String getUserId() {
        return userId;
    }

    byte[] sessionKey() {
        return sessionKey.clone();
    }

    @Override
    public String toString() {
        return "ActiveSession[userId=" + userId + "]";
    }
}
