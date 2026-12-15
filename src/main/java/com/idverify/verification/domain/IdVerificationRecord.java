package com.idverify.verification.domain;

import java.time.Instant;

public class IdVerificationRecord {

    private String verificationId;
    private String transactionId;
    private String userId;
    private IdCardType requestedIdCardType;
    private String channelCode;
    private String deviceInfo;
    private VerificationStatus status;
    private OcrResult ocrResult;
    private CopyDetectionResult copyDetectionResult;
    private RejectReasonCode rejectReasonCode;
    private String rejectReasonMessage;
    private String queuedRecordId;
    private Instant requestedAt;
    private Instant updatedAt;
    private Instant completedAt;

    public String getVerificationId() {
        return verificationId;
    }

    public void setVerificationId(String verificationId) {
        this.verificationId = verificationId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public IdCardType getRequestedIdCardType() {
        return requestedIdCardType;
    }

    public void setRequestedIdCardType(IdCardType requestedIdCardType) {
        this.requestedIdCardType = requestedIdCardType;
    }

    public String getChannelCode() {
        return channelCode;
    }

    public void setChannelCode(String channelCode) {
        this.channelCode = channelCode;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public void setStatus(VerificationStatus status) {
        this.status = status;
    }

    public OcrResult getOcrResult() {
        return ocrResult;
    }

    public void setOcrResult(OcrResult ocrResult) {
        this.ocrResult = ocrResult;
    }

    public CopyDetectionResult getCopyDetectionResult() {
        return copyDetectionResult;
    }

    public void setCopyDetectionResult(CopyDetectionResult copyDetectionResult) {
        this.copyDetectionResult = copyDetectionResult;
    }

    public RejectReasonCode getRejectReasonCode() {
        return rejectReasonCode;
    }

    public void setRejectReasonCode(RejectReasonCode rejectReasonCode) {
        this.rejectReasonCode = rejectReasonCode;
    }

    public String getRejectReasonMessage() {
        return rejectReasonMessage;
    }

    public void setRejectReasonMessage(String rejectReasonMessage) {
        this.rejectReasonMessage = rejectReasonMessage;
    }

    public String getQueuedRecordId() {
        return queuedRecordId;
    }

    public void setQueuedRecordId(String queuedRecordId) {
        this.queuedRecordId = queuedRecordId;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(Instant requestedAt) {
        this.requestedAt = requestedAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
