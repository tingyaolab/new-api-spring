package com.tingyao.ai.newapi.domain.systemsetting;

public final class SystemSettingSensitivityPolicy {

    private SystemSettingSensitivityPolicy() {
    }

    public static boolean isSensitiveKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        return key.endsWith("Token")
                || key.endsWith("Secret")
                || key.endsWith("Key")
                || key.endsWith("secret")
                || key.endsWith("api_key");
    }
}
