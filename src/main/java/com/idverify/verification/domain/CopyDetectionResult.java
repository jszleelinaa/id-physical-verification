package com.idverify.verification.domain;

public class CopyDetectionResult {

    private boolean genuine;
    private double realScore;
    private SpoofType spoofType;
    private String solutionResultCode;
    private String solutionResultMessage;

    public boolean isGenuine() {
        return genuine;
    }

    public void setGenuine(boolean genuine) {
        this.genuine = genuine;
    }

    public double getRealScore() {
        return realScore;
    }

    public void setRealScore(double realScore) {
        this.realScore = realScore;
    }

    public SpoofType getSpoofType() {
        return spoofType;
    }

    public void setSpoofType(SpoofType spoofType) {
        this.spoofType = spoofType;
    }

    public String getSolutionResultCode() {
        return solutionResultCode;
    }

    public void setSolutionResultCode(String solutionResultCode) {
        this.solutionResultCode = solutionResultCode;
    }

    public String getSolutionResultMessage() {
        return solutionResultMessage;
    }

    public void setSolutionResultMessage(String solutionResultMessage) {
        this.solutionResultMessage = solutionResultMessage;
    }
}
