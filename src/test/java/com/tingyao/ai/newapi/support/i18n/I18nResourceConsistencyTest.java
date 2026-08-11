package com.tingyao.ai.newapi.support.i18n;

import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class I18nResourceConsistencyTest {

    private static final int GO_MESSAGE_KEY_COUNT = 231;
    private static final Set<String> SPRING_EXTENSION_KEYS = Set.of(
            "twofa.setup_already_enabled",
            "twofa.setup_required",
            "twofa.already_enabled",
            "twofa.numeric_code_invalid",
            "twofa.code_retry",
            "twofa.enable_success",
            "twofa.disable_success",
            "twofa.backup_regenerate_success",
            "twofa.setup_success",
            "twofa.backup_save_failed",
            "twofa.login_session_expired",
            "twofa.locked_until",
            "twofa.admin_user_id_invalid",
            "twofa.admin_role_forbidden",
            "twofa.admin_disable_success",
            "ranking.period_invalid",
            "topup.amount_min",
            "topup.money_too_low",
            "option.linuxdo_config_required",
            "option.wechat_config_required",
            "option.github_config_required",
            "option.discord_config_required",
            "option.oidc_config_required",
            "option.email_domain_whitelist_required",
            "option.turnstile_config_required",
            "option.telegram_config_required",
            "option.theme_invalid",
            "option.group_ratio_invalid",
            "option.image_ratio_invalid",
            "option.audio_ratio_invalid",
            "option.audio_completion_ratio_invalid",
            "option.create_cache_ratio_invalid",
            "option.model_request_rate_limit_group_invalid",
            "option.model_request_rate_limit_group_invalid_limit",
            "option.model_request_rate_limit_group_limit_exceeds_max",
            "option.http_status_code_rules_invalid",
            "option.console_settings_invalid",
            "status.server_running",
            "status.database_connection_failed",
            "model.not_exists",
            "ratio_config.not_enabled",
            "pricing.module_disabled",
            "pricing.user_group",
            // Go 性能断路使用硬编码英文；Spring 按项目规范提供三语受控扩展。
            "performance.system_cpu_overloaded",
            "performance.system_memory_overloaded",
            "performance.system_disk_overloaded",
            "performance.system_overloaded",
            // Go 上传音频解析失败没有可复用消息 key；Spring 使用受控三语错误响应。
            "audio.file_invalid",
            // Go 的令牌 IP 拒绝文案为硬编码中文；Spring 按项目规范提供三语受控扩展。
            "token.client_ip_invalid",
            "token.ip_not_allowed",
            // Go 的令牌分组拒绝文案为硬编码中文；Spring 按项目规范提供三语受控扩展。
            "token.group_access_denied",
            "token.group_deprecated",
            // Go 余额刷新沿用硬编码文案；Spring 对新增用户可见响应使用受控 i18n 扩展。
            "channel.balance_update_failed",
            "channel.balance_multi_key_unsupported",
            "channel.balance_not_supported",
            "channel.codex_not_supported",
            "channel.codex_multi_key_unsupported",
            "channel.codex_credential_invalid",
            "channel.codex_refresh_failed",
            "channel.codex_credential_refreshed",
            "channel.codex_usage_fetch_failed",
            "channel.codex_usage_reset_failed",
            "channel.codex_upstream_status",
            "channel.test_usage_missing",
            "channel.test_task_active",
            "channel.model_update_task_active",
            // Go 巡检通知使用硬编码中文；Spring 按项目规范提供三语受控扩展。
            "notification.upstream_model_update.title",
            "notification.upstream_model_update.summary",
            "notification.upstream_model_update.channel_header",
            "notification.upstream_model_update.channel_item",
            "notification.upstream_model_update.channels_omitted",
            "notification.upstream_model_update.added_models",
            "notification.upstream_model_update.removed_models",
            "notification.upstream_model_update.models_omitted",
            "notification.upstream_model_update.failed_channels",
            "notification.upstream_model_update.failed_channels_omitted",
            "channel.ollama_request_required",
            "channel.ollama_unsupported",
            "channel.ollama_base_url_required",
            "channel.ollama_pull_success",
            "channel.ollama_pull_failed",
            "channel.ollama_delete_success",
            "channel.ollama_delete_failed",
            "channel.ollama_version_failed"
    );

    @Test
    void allLocaleResourcesContainSameGoAndControlledExtensionKeys() throws IOException, IllegalAccessException {
        Properties english = load("i18n/messages_en.properties");
        Properties simplifiedChinese = load("i18n/messages_zh_CN.properties");
        Properties traditionalChinese = load("i18n/messages_zh_TW.properties");

        Set<String> expectedKeys = english.stringPropertyNames();
        Set<String> goMessageKeys = new HashSet<>(expectedKeys);
        goMessageKeys.removeAll(SPRING_EXTENSION_KEYS);
        assertThat(expectedKeys).containsAll(SPRING_EXTENSION_KEYS);
        assertThat(goMessageKeys).hasSize(GO_MESSAGE_KEY_COUNT);
        assertThat(simplifiedChinese.keySet()).containsExactlyInAnyOrderElementsOf(expectedKeys);
        assertThat(traditionalChinese.keySet()).containsExactlyInAnyOrderElementsOf(expectedKeys);
        assertThat(loadMessageKeyConstants()).containsExactlyInAnyOrderElementsOf(expectedKeys);
    }

    private Properties load(String resourcePath) throws IOException {
        Properties properties = new Properties();
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream(resourcePath)) {
            assertThat(inputStream).as("resource %s", resourcePath).isNotNull();
            properties.load(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        }
        return properties;
    }

    private Set<String> loadMessageKeyConstants() throws IllegalAccessException {
        Set<String> messageKeys = new HashSet<>();
        for (Field field : I18nMessageKeys.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == String.class) {
                messageKeys.add((String) field.get(null));
            }
        }
        return messageKeys;
    }
}
