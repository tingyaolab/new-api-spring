package com.tingyao.ai.newapi.support.status.passkey;

import com.tingyao.ai.newapi.domain.option.OptionSnapshot;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.support.status.passkey.model.PasskeyStatusSettings;
import java.net.URI;
import org.springframework.stereotype.Component;

/** 按 Go GetPasskeySettings 规则组装公开状态中的 Passkey 配置。 */
@Component
public class PasskeyStatusSettingsResolver {

    public PasskeyStatusSettings resolve(OptionSnapshot optionSnapshot) {
        String serverAddress = readString(optionSnapshot, "ServerAddress", "");
        String configuredOrigins = readString(optionSnapshot, PasskeyOptionKeys.ORIGINS, "");
        String origins = configuredOrigins.isEmpty() || "[]".equals(configuredOrigins)
                ? serverAddress : configuredOrigins;
        return new PasskeyStatusSettings(
                readBoolean(optionSnapshot, PasskeyOptionKeys.ENABLED, false),
                readString(optionSnapshot, PasskeyOptionKeys.RP_DISPLAY_NAME,
                        readString(optionSnapshot, "SystemName", "New API")),
                resolveRelyingPartyId(optionSnapshot, serverAddress),
                origins,
                readBoolean(optionSnapshot, PasskeyOptionKeys.ALLOW_INSECURE_ORIGIN, false),
                readString(optionSnapshot, PasskeyOptionKeys.USER_VERIFICATION,
                        PasskeyOptionKeys.DEFAULT_USER_VERIFICATION),
                readString(optionSnapshot, PasskeyOptionKeys.ATTACHMENT_PREFERENCE, "")
        );
    }

    private String resolveRelyingPartyId(OptionSnapshot optionSnapshot, String serverAddress) {
        String configuredRelyingPartyId = readString(optionSnapshot, PasskeyOptionKeys.RP_ID, "");
        if (!configuredRelyingPartyId.isEmpty() || serverAddress.isEmpty()) {
            return configuredRelyingPartyId;
        }
        try {
            URI serverUri = URI.create(serverAddress);
            String authority = serverUri.getRawAuthority();
            return authority == null || authority.isBlank() ? serverAddress : authority;
        } catch (IllegalArgumentException exception) {
            return serverAddress;
        }
    }

    private String readString(OptionSnapshot optionSnapshot, String key, String defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        return value.trim();
    }

    private boolean readBoolean(OptionSnapshot optionSnapshot, String key, boolean defaultValue) {
        String value = optionSnapshot.get(key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String normalizedValue = value.trim();
        return "true".equalsIgnoreCase(normalizedValue) || "1".equals(normalizedValue);
    }
}
