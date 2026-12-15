package com.idverify.client.copydetection.dto;

public class CopyDetectionResponse {

    private boolean success;
    private String resultCode;
    private String resultMessage;
    private boolean genuine;
    private double realScore;
    private String spoofType;

    public boolean isSuccess() {
        return success;
    }

    public void setSuccess(boolean success) {
        this.success = success;
    }

    public String getResultCode() {
        return resultCode;
    }

    public void setResultCode(String resultCode) {
        this.resultCode = resultCode;
    }

    public String getResultMessage() {
        return resultMessage;
    }

    public void setResultMessage(String resultMessage) {
        this.resultMessage = resultMessage;
    }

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

    public String getSpoofType() {
        return spoofType;
    }

    public void setSpoofType(String spoofType) {
        this.spoofType = spoofType;
    }
}
