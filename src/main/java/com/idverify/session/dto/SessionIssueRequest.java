package com.idverify.session.dto;

import javax.validation.constraints.NotBlank;

public class SessionIssueRequest {

    /**
     * Base64-encoded X.509 (SubjectPublicKeyInfo) RSA public key, at least 2048 bits.
     */
    @NotBlank
    private String webPublicKey;

    public SessionIssueRequest() {
    }

    public SessionIssueRequest(String webPublicKey) {
        this.webPublicKey = webPublicKey;
    }

    public String getWebPublicKey() {
        return webPublicKey;
    }

    public void setWebPublicKey(String webPublicKey) {
        this.webPublicKey = webPublicKey;
    }
}
