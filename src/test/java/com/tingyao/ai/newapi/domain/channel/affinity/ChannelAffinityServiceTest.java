package com.tingyao.ai.newapi.domain.channel.affinity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 亲和性主链路 preselect / recordSuccess 端到端校验
 * 骨架期只覆盖 gjson keySource + 基础 model/path 匹配 + cache 命中/未命中
 */
class ChannelAffinityServiceTest {

    private static final String RULE_NAME = "prompt-cache-key";
    private static final String MODEL_NAME = "gpt-4o";
    private static final String REQUEST_PATH = "/v1/chat/completions";
    private static final String USING_GROUP = "default";

    private final ObjectMapper objectMapper = new ObjectMapper();

    private ChannelAffinitySettingProvider settingProvider;
    private ChannelAffinityCache affinityCache;
    private ChannelAffinityService affinityService;

    @BeforeEach
    void setUp() {
        settingProvider = new ChannelAffinitySettingProvider();
        settingProvider.getSetting().setRules(newRules());
        affinityCache = new ChannelAffinityCache(settingProvider);
        affinityService = new ChannelAffinityService(settingProvider, affinityCache);
    }

    @Test
    void preselectReturnsEmptyWhenRulesAreEmpty() {
        settingProvider.getSetting().setRules(new ArrayList<>());

        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, readJson("{\"prompt_cache_key\":\"u-123\"}"));

        assertThat(result.isMatched()).isFalse();
    }

    @Test
    void preselectReturnsEmptyWhenValueMissing() {
        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, readJson("{}"));

        assertThat(result.isMatched()).isFalse();
    }

    @Test
    void preselectMatchesGjsonPathButChannelIdIsNullBeforeSuccess() {
        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, readJson("{\"prompt_cache_key\":\"u-123\"}"));

        assertThat(result.isMatched()).isTrue();
        assertThat(result.hasPreferredChannel()).isFalse();
        assertThat(result.getCacheKey()).startsWith(ChannelAffinityCache.NAMESPACE + ":");
        assertThat(result.getRuleName()).isEqualTo(RULE_NAME);
    }

    @Test
    void recordSuccessThenPreselectReturnsPreferredChannel() {
        JsonNode requestBody = readJson("{\"prompt_cache_key\":\"u-123\"}");

        ChannelAffinityPreselectResult first = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, requestBody);
        affinityService.recordSuccess(first, 101);

        ChannelAffinityPreselectResult second = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, requestBody);

        assertThat(second.hasPreferredChannel()).isTrue();
        assertThat(second.getPreferredChannelId()).isEqualTo(101);
        assertThat(second.getCacheKey()).isEqualTo(first.getCacheKey());
    }

    @Test
    void recordSuccessIgnoresUnmatchedPreselect() {
        ChannelAffinityPreselectResult empty = ChannelAffinityPreselectResult.empty();
        affinityService.recordSuccess(empty, 101);

        assertThat(affinityCache.estimatedSize()).isZero();
    }

    @Test
    void preselectSkipsWhenModelRegexNotMatch() {
        ChannelAffinityPreselectResult result = affinityService.preselect(
                "claude-3", REQUEST_PATH, USING_GROUP, readJson("{\"prompt_cache_key\":\"u-123\"}"));

        assertThat(result.isMatched()).isFalse();
    }

    @Test
    void preselectSupportsDotPathAndFallsBackToNextKeySource() {
        settingProvider.getSetting().setRules(List.of(newRuleWithMultiKeySources()));

        JsonNode requestBody = readJson("{\"metadata\":{\"user_id\":\"nested-user\"}}");
        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME, REQUEST_PATH, USING_GROUP, requestBody);

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getCacheKey()).contains("nested-user");
    }

    @Test
    void defaultCodexCliTraceRuleMatchesPromptCacheKeyAndSkipsRetryOnFailure() {
        ChannelAffinitySettingProvider defaultProvider = new ChannelAffinitySettingProvider();
        ChannelAffinityService defaultService = new ChannelAffinityService(
                defaultProvider,
                new ChannelAffinityCache(defaultProvider)
        );

        ChannelAffinityPreselectResult result = defaultService.preselect(
                "gpt-5-codex",
                "/v1/responses",
                "default",
                readJson("{\"prompt_cache_key\":\"trace-123\"}")
        );

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getRuleName()).isEqualTo("codex cli trace");
        assertThat(result.isSkipRetryOnFailure()).isTrue();
        assertThat(result.getCacheKey()).contains("default", "codex cli trace");
    }

    @Test
    void preselectSupportsRequestHeaderKeySourceWithCaseInsensitiveHeaderName() {
        ChannelAffinityRule rule = newRuleWithRequestHeaderSource();
        settingProvider.getSetting().setRules(List.of(rule));

        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME,
                REQUEST_PATH,
                USING_GROUP,
                readJson("{}"),
                Map.of("x-affinity-key", " header-user ")
        );

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getCacheKey()).contains("header-user");
    }

    @Test
    void preselectHonorsUserAgentIncludeBeforeExtractingKey() {
        ChannelAffinityRule rule = newRuleWithUserAgentInclude();
        settingProvider.getSetting().setRules(List.of(rule));

        ChannelAffinityPreselectResult matched = affinityService.preselect(
                MODEL_NAME,
                REQUEST_PATH,
                USING_GROUP,
                readJson("{\"prompt_cache_key\":\"ua-user\"}"),
                Map.of("User-Agent", "Codex-CLI-Test/1.0")
        );
        ChannelAffinityPreselectResult missed = affinityService.preselect(
                MODEL_NAME,
                REQUEST_PATH,
                USING_GROUP,
                readJson("{\"prompt_cache_key\":\"ua-user\"}"),
                Map.of("User-Agent", "browser")
        );

        assertThat(matched.isMatched()).isTrue();
        assertThat(missed.isMatched()).isFalse();
    }

    @Test
    void preselectSupportsContextIntKeySource() {
        ChannelAffinityRule rule = newRuleWithContextSource("context_int", "token_id");
        settingProvider.getSetting().setRules(List.of(rule));

        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME,
                REQUEST_PATH,
                USING_GROUP,
                readJson("{}"),
                Map.of(),
                Map.of("token_id", 10086),
                Map.of()
        );

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getCacheKey()).contains("10086");
    }

    @Test
    void preselectSupportsContextStringKeySource() {
        ChannelAffinityRule rule = newRuleWithContextSource("context_string", "token_name");
        settingProvider.getSetting().setRules(List.of(rule));

        ChannelAffinityPreselectResult result = affinityService.preselect(
                MODEL_NAME,
                REQUEST_PATH,
                USING_GROUP,
                readJson("{}"),
                Map.of(),
                Map.of(),
                Map.of("token_name", " cli-token ")
        );

        assertThat(result.isMatched()).isTrue();
        assertThat(result.getCacheKey()).contains("cli-token");
    }

    private List<ChannelAffinityRule> newRules() {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName(RULE_NAME);
        rule.setModelRegex(List.of("^gpt-4o$"));
        rule.setPathRegex(List.of("/v1/chat/completions"));
        rule.setKeySources(List.of(new ChannelAffinityKeySource("gjson", null, "prompt_cache_key")));
        rule.setTtlSeconds(60);
        rule.setIncludeRuleName(true);
        rule.setIncludeModelName(true);
        List<ChannelAffinityRule> rules = new ArrayList<>();
        rules.add(rule);
        return rules;
    }

    private ChannelAffinityRule newRuleWithMultiKeySources() {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName(RULE_NAME);
        rule.setModelRegex(List.of("^gpt-4o$"));
        rule.setKeySources(List.of(
                new ChannelAffinityKeySource("gjson", null, "prompt_cache_key"),
                new ChannelAffinityKeySource("gjson", null, "metadata.user_id")
        ));
        rule.setTtlSeconds(60);
        return rule;
    }

    private ChannelAffinityRule newRuleWithRequestHeaderSource() {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName("header-affinity");
        rule.setModelRegex(List.of("^gpt-4o$"));
        rule.setPathRegex(List.of("/v1/chat/completions"));
        rule.setKeySources(List.of(new ChannelAffinityKeySource("request_header", "X-Affinity-Key", null)));
        rule.setTtlSeconds(60);
        return rule;
    }

    private ChannelAffinityRule newRuleWithUserAgentInclude() {
        ChannelAffinityRule rule = newRules().get(0);
        rule.setUserAgentInclude(List.of("codex-cli"));
        return rule;
    }

    private ChannelAffinityRule newRuleWithContextSource(String type, String key) {
        ChannelAffinityRule rule = new ChannelAffinityRule();
        rule.setName("context-affinity");
        rule.setModelRegex(List.of("^gpt-4o$"));
        rule.setPathRegex(List.of("/v1/chat/completions"));
        rule.setKeySources(List.of(new ChannelAffinityKeySource(type, key, null)));
        rule.setTtlSeconds(60);
        return rule;
    }

    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
