package com.tingyao.ai.newapi.domain.relay.override;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParamOverrideEngineTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ParamOverrideEngine engine = new ParamOverrideEngine(objectMapper);

    @Test
    void shouldApplyLegacyAndOperationRules() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "temperature": 0,
                  "operations": [
                    {"mode":"set","path":"messages.0.content","value":"changed"},
                    {"mode":"copy","from":"messages.0.content","to":"copy"},
                    {"mode":"append","path":"tags","value":"b"},
                    {"mode":"delete","path":"remove"}
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel), objectMapper.readTree("""
                {"messages":[{"content":"original"}],"tags":["a"],"remove":true}
                """));

        assertThat(result.getRequestBody().path("temperature").intValue()).isZero();
        assertThat(result.getRequestBody().path("messages").get(0).path("content").textValue()).isEqualTo("changed");
        assertThat(result.getRequestBody().path("copy").textValue()).isEqualTo("changed");
        assertThat(result.getRequestBody().path("tags")).extracting(JsonNode::textValue).containsExactly("a", "b");
        assertThat(result.getRequestBody().has("remove")).isFalse();
    }

    @Test
    void shouldUseContextConditionAndCollectRuntimeHeaders() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "operations": [
                    {
                      "mode":"set",
                      "path":"temperature",
                      "value":0.2,
                      "conditions":[{"path":"upstream_model","mode":"prefix","value":"gpt-"}]
                    },
                    {"mode":"set_header","path":"X-Mode","value":"fast"},
                    {"mode":"pass_headers","value":["X-Client"]}
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel), objectMapper.readTree("{\"temperature\":1}"));

        assertThat(result.getRequestBody().path("temperature").decimalValue()).isEqualByComparingTo("0.2");
        assertThat(result.getRuntimeHeaders()).containsEntry("x-mode", "fast").containsEntry("x-client", "client-value");
    }

    @Test
    void shouldRejectUnknownOperationBeforeUpstreamCall() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("{\"operations\":[{\"mode\":\"unknown\"}]}");

        assertThatThrownBy(() -> engine.apply(context(channel), objectMapper.readTree("{}")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("unknown param override operation");
    }

    @Test
    void shouldPruneObjectsAndSynchronizeMissingFields() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "operations": [
                    {"mode":"prune_objects","path":"messages","value":"hidden"},
                    {"mode":"sync_fields","from":"header:X-Trace","to":"json:trace"}
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel), objectMapper.readTree("""
                {
                  "messages":[{"type":"visible"},{"type":"hidden"}],
                  "trace":""
                }
                """));

        assertThat(result.getRequestBody().path("messages")).hasSize(1);
        assertThat(result.getRequestBody().path("messages").get(0).path("type").textValue()).isEqualTo("visible");
        assertThat(result.getRequestBody().path("trace").textValue()).isEqualTo("trace-value");
    }

    @Test
    void shouldReturnConfiguredBusinessStatus() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {"operations":[{"mode":"return_error","value":{"message":"blocked","status_code":418}}]}
                """);

        assertThatThrownBy(() -> engine.apply(context(channel), objectMapper.readTree("{}")))
                .isInstanceOf(BusinessException.class)
                .satisfies(exception -> assertThat(((BusinessException) exception).getResponseStatusCode()).isEqualTo(418));
    }

    @Test
    void shouldApplyChannelAffinityParamOverrideTemplateWithoutChannelOverride() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        ChannelAffinityPreselectResult preselect = preselectWithTemplate("""
                {"operations":[{"mode":"pass_headers","value":["X-Client"],"keep_origin":true}]}
                """);

        RelayOverrideResult result = engine.apply(context(channel, preselect), objectMapper.readTree("{}"));

        assertThat(result.getRuntimeHeaders()).containsEntry("x-client", "client-value");
    }

    @Test
    void shouldMergeChannelAffinityTemplateBeforeChannelOperationsAndKeepChannelFields() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "temperature": 1,
                  "operations": [
                    {"mode":"set_header","path":"X-Order","value":"channel"}
                  ]
                }
                """);
        ChannelAffinityPreselectResult preselect = preselectWithTemplate("""
                {
                  "temperature": 0,
                  "operations": [
                    {"mode":"set_header","path":"X-Order","value":"template"},
                    {"mode":"set","path":"template_applied","value":true}
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel, preselect), objectMapper.readTree("{}"));

        assertThat(result.getRequestBody().path("temperature").intValue()).isEqualTo(1);
        assertThat(result.getRequestBody().path("template_applied").booleanValue()).isTrue();
        assertThat(result.getRuntimeHeaders()).containsEntry("x-order", "channel");
    }

    @Test
    void shouldAuditSensitiveOverridesAndIgnoreOrdinaryParameters() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "temperature": 0.2,
                  "operations": [
                    {"mode":"set","path":"model","value":"gpt-upstream"},
                    {"mode":"set","path":"messages.*.content","value":"redacted"}
                  ]
                }
                """);
        RelayContext relayContext = context(channel);

        engine.apply(relayContext, objectMapper.readTree("""
                {"model":"client-model","messages":[{"content":"a"},{"content":"b"}]}
                """));

        assertThat(relayContext.getParamOverrideAudit()).containsExactly(
                "set model = gpt-upstream",
                "set messages.0.content = redacted",
                "set messages.1.content = redacted");
    }

    @Test
    void shouldUseRuntimeHeaderWrittenByPreviousOperationInCondition() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "operations": [
                    {"mode":"set_header","path":"X-Debug-Mode","value":"enabled"},
                    {
                      "mode":"set",
                      "path":"temperature",
                      "value":0.1,
                      "conditions":[{"path":"header_override.x-debug-mode","mode":"full","value":"enabled"}]
                    }
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel),
                objectMapper.readTree("{\"temperature\":0.7}"));

        assertThat(result.getRequestBody().path("temperature").decimalValue()).isEqualByComparingTo("0.1");
        assertThat(result.getRuntimeHeaders()).containsEntry("x-debug-mode", "enabled");
    }

    @Test
    void shouldExposeNormalizedOriginalRequestHeadersToConditions() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setParamOverride("""
                {
                  "operations": [{
                    "mode":"set",
                    "path":"temperature",
                    "value":0.1,
                    "conditions":[{
                      "path":"request_headers.x-client",
                      "mode":"full",
                      "value":"client-value"
                    }]
                  }]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel),
                objectMapper.readTree("{\"temperature\":0.7}"));

        assertThat(result.getRequestBody().path("temperature").decimalValue()).isEqualByComparingTo("0.1");
    }

    @Test
    void shouldTreatRuntimeHeadersAsFinalAfterParamOverride() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setHeaderOverride("{\"X-Mode\":\"legacy\",\"X-Delete\":\"remove\"}");
        channel.setParamOverride("""
                {
                  "operations": [
                    {"mode":"set_header","path":"X-Mode","value":"runtime"},
                    {"mode":"delete_header","path":"X-Delete"}
                  ]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel), objectMapper.readTree("{}"));
        Map<String, String> resolvedHeaders = new HeaderOverrideEngine(objectMapper).resolve(
                channel.getHeaderOverride(), result.getRuntimeHeaders(), Map.of(), "channel-key", false,
                result.isRuntimeHeadersFinal());

        assertThat(result.isRuntimeHeadersFinal()).isTrue();
        assertThat(resolvedHeaders).containsEntry("x-mode", "runtime").doesNotContainKey("x-delete");
    }

    @Test
    void shouldRewriteCommaSeparatedHeaderTokensWithMapping() throws Exception {
        ChannelEntity channel = new ChannelEntity();
        channel.setHeaderOverride("""
                {"anthropic-beta":"advanced-tool-use-2025-11-20, computer-use-2025-01-24"}
                """);
        channel.setParamOverride("""
                {
                  "operations": [{
                    "mode":"set_header",
                    "path":"anthropic-beta",
                    "value":{
                      "advanced-tool-use-2025-11-20":null,
                      "computer-use-2025-01-24":"computer-use-2025-01-24",
                      "$append":["context-1m-2025-08-07","computer-use-2025-01-24"]
                    }
                  }]
                }
                """);

        RelayOverrideResult result = engine.apply(context(channel), objectMapper.readTree("{}"));

        assertThat(result.getRuntimeHeaders()).containsEntry(
                "anthropic-beta", "computer-use-2025-01-24,context-1m-2025-08-07");
    }

    private RelayContext context(ChannelEntity channel) {
        return context(channel, ChannelAffinityPreselectResult.empty());
    }

    private RelayContext context(ChannelEntity channel, ChannelAffinityPreselectResult preselect) {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("client-model");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request,
                objectMapper.createObjectNode(),
                new byte[0],
                "/v1/chat/completions",
                Map.of("X-Client", "client-value", "X-Trace", "trace-value")
        );
        return new RelayContext(null, validatedRequest, "default", "client-model", "gpt-upstream", 0,
                null, channel, preselect);
    }

    private ChannelAffinityPreselectResult preselectWithTemplate(String templateJson) throws Exception {
        return ChannelAffinityPreselectResult.of(
                null,
                "new-api:channel_affinity:v1:test",
                3600,
                "test-rule",
                "default",
                "fingerprint",
                false,
                objectMapper.readTree(templateJson)
        );
    }
}
