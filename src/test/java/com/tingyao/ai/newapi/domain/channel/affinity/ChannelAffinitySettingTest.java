package com.tingyao.ai.newapi.domain.channel.affinity;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 校验亲和性总设置与 Provider 默认规则
 */
class ChannelAffinitySettingTest {

    @Test
    void pojoDefaultsKeepRulesEmptyForManualOverride() {
        ChannelAffinitySetting setting = new ChannelAffinitySetting();

        assertThat(setting.isEnabled()).isTrue();
        assertThat(setting.isSwitchOnSuccess()).isTrue();
        assertThat(setting.isKeepOnChannelDisabled()).isFalse();
        assertThat(setting.getMaxEntries()).isEqualTo(100_000);
        assertThat(setting.getDefaultTtlSeconds()).isEqualTo(3600);
        assertThat(setting.getRules()).isNotNull().isEmpty();
    }

    @Test
    void providerDefaultRulesMatchGoCodexAndClaudeCliTraceRules() {
        ChannelAffinitySetting setting = new ChannelAffinitySettingProvider().getSetting();

        assertThat(setting.getRules()).hasSize(2);
        ChannelAffinityRule codexRule = setting.getRules().get(0);
        assertThat(codexRule.getName()).isEqualTo("codex cli trace");
        assertThat(codexRule.getModelRegex()).containsExactly("^gpt-.*$");
        assertThat(codexRule.getPathRegex()).containsExactly("/v1/responses");
        assertThat(codexRule.getKeySources()).hasSize(1);
        assertThat(codexRule.getKeySources().get(0).getType()).isEqualTo("gjson");
        assertThat(codexRule.getKeySources().get(0).getPath()).isEqualTo("prompt_cache_key");
        assertThat(codexRule.isSkipRetryOnFailure()).isTrue();
        assertThat(codexRule.isIncludeUsingGroup()).isTrue();
        assertThat(codexRule.isIncludeRuleName()).isTrue();
        assertPassHeaderTemplateContains(codexRule, "Originator", "X-Codex-Turn-State");

        ChannelAffinityRule claudeRule = setting.getRules().get(1);
        assertThat(claudeRule.getName()).isEqualTo("claude cli trace");
        assertThat(claudeRule.getModelRegex()).containsExactly("^claude-.*$");
        assertThat(claudeRule.getPathRegex()).containsExactly("/v1/messages");
        assertThat(claudeRule.getKeySources().get(0).getPath()).isEqualTo("metadata.user_id");
        assertThat(claudeRule.isSkipRetryOnFailure()).isTrue();
        assertThat(claudeRule.isIncludeUsingGroup()).isTrue();
        assertThat(claudeRule.isIncludeRuleName()).isTrue();
        assertPassHeaderTemplateContains(claudeRule, "X-Stainless-Arch", "Anthropic-Version");
    }

    @Test
    void setRulesToleratesNullAsEmptyList() {
        ChannelAffinitySetting setting = new ChannelAffinitySetting();
        setting.setRules(null);

        assertThat(setting.getRules()).isNotNull().isEmpty();
    }

    @SuppressWarnings("unchecked")
    private void assertPassHeaderTemplateContains(ChannelAffinityRule rule, String firstHeader, String secondHeader) {
        assertThat(rule.getParamOverrideTemplate()).isInstanceOf(Map.class);
        Map<String, Object> template = (Map<String, Object>) rule.getParamOverrideTemplate();

        assertThat(template.toString()).contains("pass_headers", firstHeader, secondHeader, "keep_origin");
    }
}
