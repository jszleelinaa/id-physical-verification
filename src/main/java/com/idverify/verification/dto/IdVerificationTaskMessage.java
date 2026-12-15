package com.idverify.verification.dto;

import com.idverify.verification.domain.IdCardType;
import java.time.Instant;

/**
 * Lightweight task payload enqueued into the generic Redis Stream Queue.
 * Raw ID images are stored encrypted in Redis with TTL instead of being embedded in stream records.
 */
public class IdVerificationTaskMessage {

    private String verificationId;
    private String transactionId;
    private String userId;
    private IdCardType idCardType;
    private String channelCode;
    private Instant requestedAt;

    public IdVerificationTaskMessage() {
    }

    public IdVerificationTaskMessage(
            String verificationId,
            String transactionId,
            String userId,
            IdCardType idCardType,
            String channelCode,
            Instant requestedAt) {
        this.verificationId = verificationId;
        this.transactionId = transactionId;
        this.userId = userId;
        this.idCardType = idCardType;
        this.channelCode = channelCode;
        this.requestedAt = requestedAt;
    }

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

    public IdCardType getIdCardType() {
        return idCardType;
    }

    public void setIdCardType(IdCardType idCardType) {
        this.idCardType = idCardType;
    }

    public String getChannelCode() {
        return channelCode;
    }

    public void setChannelCode(String channelCode) {
        this.channelCode = channelCode;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public void setRequestedAt(Instant requestedAt) {
        this.requestedAt = requestedAt;
    }
}
