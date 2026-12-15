package com.idverify.client.core.dto;

public class AuthenticityCheckResultPayload {

    public static final String GENUINE = "GENUINE";
    public static final String FAKE = "FAKE";

    private String verdict;

    public AuthenticityCheckResultPayload() {
    }

    public AuthenticityCheckResultPayload(String verdict) {
        this.verdict = verdict;
    }

    public String getVerdict() {
        return verdict;
    }

    public void setVerdict(String verdict) {
        this.verdict = verdict;
    }
}
