package com.idverify.verification.dto;

import com.idverify.session.EncryptedPayload;
import com.idverify.verification.domain.IdCardType;
import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

public class IdVerificationSubmitRequest {

    @NotNull
    private IdCardType idCardType;

    @NotBlank
    @Size(max = 20)
    private String channelCode;

    @Size(max = 200)
    private String deviceInfo;

    @Size(max = 64)
    private String transactionId;

    /**
     * ID card image bytes encrypted with the session key.
     */
    @NotNull
    @Valid
    private EncryptedPayload encryptedImage;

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

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public EncryptedPayload getEncryptedImage() {
        return encryptedImage;
    }

    public void setEncryptedImage(EncryptedPayload encryptedImage) {
        this.encryptedImage = encryptedImage;
    }
}
