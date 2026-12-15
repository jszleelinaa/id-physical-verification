package com.idverify.verification.dto;

import com.idverify.session.EncryptedPayload;
import javax.validation.Valid;
import javax.validation.constraints.NotNull;

public class IdVerificationConfirmRequest {

    /**
     * Session-key encrypted JSON of {@link ConfirmInput}.
     */
    @NotNull
    @Valid
    private EncryptedPayload encryptedInput;

    public IdVerificationConfirmRequest() {
    }

    public IdVerificationConfirmRequest(EncryptedPayload encryptedInput) {
        this.encryptedInput = encryptedInput;
    }

    public EncryptedPayload getEncryptedInput() {
        return encryptedInput;
    }

    public void setEncryptedInput(EncryptedPayload encryptedInput) {
        this.encryptedInput = encryptedInput;
    }
}
