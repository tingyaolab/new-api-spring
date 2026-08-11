package com.tingyao.ai.newapi.domain.security.passkey.model;

import lombok.Getter;

import java.util.List;

/** 当前请求生效的 Passkey 动态配置快照。 */
@Getter
public class PasskeySettings {

    private final String displayName;
    private final String relyingPartyId;
    private final List<String> origins;
    private final String userVerification;
    private final String attachmentPreference;

    public PasskeySettings(String displayName,
                           String relyingPartyId,
                           List<String> origins,
                           String userVerification,
                           String attachmentPreference) {
        this.displayName = displayName;
        this.relyingPartyId = relyingPartyId;
        this.origins = origins;
        this.userVerification = userVerification;
        this.attachmentPreference = attachmentPreference;
    }
}
