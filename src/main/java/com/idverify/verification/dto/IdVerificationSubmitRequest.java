package com.idverify.verification.dto;

import com.idverify.verification.domain.IdCardType;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

public class IdVerificationSubmitRequest {

    @Size(max = 64, message = "transactionId must be at most 64 characters.")
    private String transactionId;

    @NotBlank(message = "userId is required.")
    @Size(max = 64, message = "userId must be at most 64 characters.")
    private String userId;

    @NotNull(message = "idCardType is required.")
    private IdCardType idCardType;

    @NotBlank(message = "imageBase64 is required.")
    private String imageBase64;

    @NotBlank(message = "channelCode is required.")
    @Size(max = 32, message = "channelCode must be at most 32 characters.")
    private String channelCode;

    @Size(max = 256, message = "deviceInfo must be at most 256 characters.")
    private String deviceInfo;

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

    public String getImageBase64() {
        return imageBase64;
    }

    public void setImageBase64(String imageBase64) {
        this.imageBase64 = imageBase64;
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
}
