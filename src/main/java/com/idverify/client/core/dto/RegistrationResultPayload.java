package com.idverify.client.core.dto;

public class RegistrationResultPayload {

    private boolean registered;
    private String registrationId;

    public RegistrationResultPayload() {
    }

    public RegistrationResultPayload(boolean registered, String registrationId) {
        this.registered = registered;
        this.registrationId = registrationId;
    }

    public boolean isRegistered() {
        return registered;
    }

    public void setRegistered(boolean registered) {
        this.registered = registered;
    }

    public String getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(String registrationId) {
        this.registrationId = registrationId;
    }
}
