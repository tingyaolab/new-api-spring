package com.tingyao.ai.newapi.domain.channel.affinity;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 亲和性配置提供者
 * 默认规则对齐 Go setting/operation_setting/channel_affinity_setting.go
 * 后续接入 OptionSnapshot 后仍由此类统一合并运行时配置源
 */
@Component
public class ChannelAffinitySettingProvider {

    private static final List<String> CODEX_CLI_PASS_THROUGH_HEADERS = List.of(
            "Originator",
            "Session_id",
            "Thread_id",
            "Session-Id",
            "Thread-Id",
            "X-Client-Request-Id",
            "User-Agent",
            "X-Codex-Beta-Features",
            "X-Codex-Turn-State",
            "X-Codex-Turn-Metadata",
            "X-Codex-Window-Id",
            "X-Codex-Parent-Thread-Id",
            "X-OpenAI-Subagent",
            "X-OpenAI-Memgen-Request",
            "X-ResponsesAPI-Include-Timing-Metrics",
            "X-OpenAI-Internal-Codex-Responses-Lite"
    );

    private static final List<String> CLAUDE_CLI_PASS_THROUGH_HEADERS = List.of(
            "X-Stainless-Arch",
            "X-Stainless-Lang",
            "X-Stainless-Os",
            "X-Stainless-Package-Version",
            "X-Stainless-Retry-Count",
            "X-Stainless-Runtime",
            "X-Stainless-Runtime-Version",
            "X-Stainless-Timeout",
            "User-Agent",
            "X-App",
            "Anthropic-Beta",
            "Anthropic-Dangerous-Direct-Browser-Access",
            "Anthropic-Version"
    );

    private final ChannelAffinitySetting defaultSetting = buildDefaultSetting();

    public ChannelAffinitySetting getSetting() {
        return defaultSetting;
    }

    private ChannelAffinitySetting buildDefaultSetting() {
        ChannelAffinitySetting setting = new ChannelAffinitySetting();
        setting.setRules(List.of(buildCodexCliTraceRule(), buildClaudeCliTraceRule()));
        return setting;
    }

    private ChannelAffinityRule buildCodexCliTraceRule() {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName("codex cli trace");
        rule.setModelRegex(List.of("^gpt-.*$"));
        rule.setPathRegex(List.of("/v1/responses"));
        rule.setKeySources(List.of(new ChannelAffinityKeySource("gjson", null, "prompt_cache_key")));
        rule.setParamOverrideTemplate(buildPassHeaderTemplate(CODEX_CLI_PASS_THROUGH_HEADERS));
        fillCommonRuleFields(rule);
        return rule;
    }

    private ChannelAffinityRule buildClaudeCliTraceRule() {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName("claude cli trace");
        rule.setModelRegex(List.of("^claude-.*$"));
        rule.setPathRegex(List.of("/v1/messages"));
        rule.setKeySources(List.of(new ChannelAffinityKeySource("gjson", null, "metadata.user_id")));
        rule.setParamOverrideTemplate(buildPassHeaderTemplate(CLAUDE_CLI_PASS_THROUGH_HEADERS));
        fillCommonRuleFields(rule);
        return rule;
    }

    private void fillCommonRuleFields(ChannelAffinityRule rule) {
        rule.setValueRegex("");
        rule.setTtlSeconds(0);
        rule.setSkipRetryOnFailure(true);
        rule.setIncludeUsingGroup(true);
        rule.setIncludeRuleName(true);
    }

    private Map<String, Object> buildPassHeaderTemplate(List<String> headers) {
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("mode", "pass_headers");
        operation.put("value", new ArrayList<>(headers));
        operation.put("keep_origin", true);

        Map<String, Object> template = new LinkedHashMap<>();
        template.put("operations", List.of(operation));
        return template;
    }
}
