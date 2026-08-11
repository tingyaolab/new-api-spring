package com.tingyao.ai.newapi.domain.security.passkey.model;

/** 三种 Passkey ceremony 使用独立 session key，避免挑战值串用。 */
public enum PasskeyCeremonyType {

    REGISTRATION("passkey_registration_session"),
    LOGIN("passkey_login_session"),
    VERIFICATION("passkey_verify_session");

    private final String sessionKey;

    PasskeyCeremonyType(String sessionKey) {
        this.sessionKey = sessionKey;
    }

    public String getSessionKey() {
        return sessionKey;
    }
}
