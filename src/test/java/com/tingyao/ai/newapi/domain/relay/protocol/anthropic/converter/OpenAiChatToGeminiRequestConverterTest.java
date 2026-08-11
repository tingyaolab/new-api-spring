package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.config.GeminiGenerationConfigMapper;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.config.GeminiThinkingConfigAdapter;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.media.GeminiMediaResolver;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.schema.GeminiSchemaCleaner;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.signature.GeminiThoughtSignatureService;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenAiChatToGeminiRequestConverterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void convertsOpenAiChatContentToolsAndGenerationConfigToGemini() throws Exception {
        OpenAiChatToGeminiRequestConverter converter = converter(settingsResolver());
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getUpstreamModel()).thenReturn("gemini-image");
        ObjectNode openAiRequest = (ObjectNode) objectMapper.readTree("""
                {
                  "max_tokens":128,"max_completion_tokens":256,"temperature":0.7,"top_p":0.8,"seed":7,
                  "stop":["A","B","C","D","E","F"],
                  "tool_choice":{"type":"function","function":{"name":"weather"}},
                  "response_format":{"type":"json_schema","json_schema":{"name":"answer","schema":
                    {"type":"object","properties":{"ok":{"type":"boolean"}},"additionalProperties":false}}},
                  "extra_body":{"google":{"thinking_config":{"thinking_budget":1000,"include_thoughts":true},
                    "image_config":{"aspect_ratio":"16:9","image_size":"2K"}}},
                  "tools":[{"type":"function","function":{"name":"weather","description":"weather query",
                    "parameters":{"type":"object","additionalProperties":false,
                    "properties":{"city":{"type":["string","null"],"unsupported":true}}}}}],
                  "messages":[
                    {"role":"system","content":"follow the rules"},
                    {"role":"user","content":[{"type":"text","text":"show image"},
                      {"type":"image_url","image_url":{"url":"data:image/png;base64,aGVsbG8="}}]},
                    {"role":"assistant","tool_calls":[{"id":"call_1","type":"function",
                      "function":{"name":"weather","arguments":"{\\"city\\":\\"Beijing\\"}"}}]},
                    {"role":"tool","tool_call_id":"call_1","content":"{\\"temperature\\":20}"}
                  ]
                }
                """);

        ObjectNode geminiRequest = converter.convert(relayContext, openAiRequest);

        assertThat(geminiRequest.path("generationConfig").path("temperature").asDouble()).isEqualTo(0.7d);
        assertThat(geminiRequest.path("generationConfig").path("topP").asDouble()).isEqualTo(0.8d);
        assertThat(geminiRequest.path("generationConfig").path("maxOutputTokens").asInt()).isEqualTo(256);
        assertThat(geminiRequest.path("generationConfig").path("seed").asInt()).isEqualTo(7);
        assertThat(geminiRequest.path("generationConfig").path("stopSequences").size()).isEqualTo(5);
        assertThat(geminiRequest.path("generationConfig").path("responseModalities").get(1).asText()).isEqualTo("IMAGE");
        assertThat(geminiRequest.path("generationConfig").path("responseMimeType").asText())
                .isEqualTo("application/json");
        assertThat(geminiRequest.path("generationConfig").path("responseSchema").path("type").asText())
                .isEqualTo("OBJECT");
        assertThat(geminiRequest.path("generationConfig").path("thinkingConfig").path("thinkingBudget").asInt())
                .isEqualTo(1000);
        assertThat(geminiRequest.path("generationConfig").path("imageConfig").path("aspectRatio").asText())
                .isEqualTo("16:9");
        assertThat(geminiRequest.path("toolConfig").path("functionCallingConfig")
                .path("allowedFunctionNames").get(0).asText()).isEqualTo("weather");
        assertThat(geminiRequest.path("safetySettings").size()).isEqualTo(4);
        assertThat(geminiRequest.path("safetySettings").get(0).path("threshold").asText()).isEqualTo("OFF");
        assertThat(geminiRequest.path("systemInstruction").path("parts").get(0).path("text").asText())
                .isEqualTo("follow the rules");
        assertThat(geminiRequest.path("contents").get(0).path("parts").get(1)
                .path("inlineData").path("mimeType").asText()).isEqualTo("image/png");
        assertThat(geminiRequest.path("contents").get(1).path("role").asText()).isEqualTo("model");
        assertThat(geminiRequest.path("contents").get(1).path("parts").get(0)
                .path("functionCall").path("args").path("city").asText()).isEqualTo("Beijing");
        assertThat(geminiRequest.path("contents").get(1).path("parts").get(0)
                .path("thoughtSignature").asText()).isEqualTo("context_engineering_is_the_way_to_go");
        assertThat(geminiRequest.path("contents").get(2).path("parts").get(0)
                .path("functionResponse").path("name").asText()).isEqualTo("weather");
        assertThat(geminiRequest.path("tools").get(0).path("functionDeclarations").get(0)
                .path("parameters").path("type").asText()).isEqualTo("OBJECT");
        assertThat(geminiRequest.path("tools").get(0).path("functionDeclarations").get(0)
                .path("parameters").has("additionalProperties")).isFalse();
    }

    @Test
    void appliesConfiguredThinkingAdapterForThinkingModel() throws Exception {
        GeminiSettingsResolver resolver = settingsResolver("""
                {"thinking_adapter_enabled":true,"thinking_adapter_budget_tokens_percentage":0.5}
                """);
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getUpstreamModel()).thenReturn("gemini-2.5-pro-thinking");
        ObjectNode request = (ObjectNode) objectMapper.readTree("""
                {"max_completion_tokens":1000,"messages":[{"role":"assistant","content":"answer"}]}
                """);

        ObjectNode result = converter(resolver).convert(relayContext, request);

        assertThat(result.path("generationConfig").path("thinkingConfig").path("thinkingBudget").asInt())
                .isEqualTo(500);
        assertThat(result.path("contents").get(0).path("parts").get(0).path("thoughtSignature").asText())
                .isEqualTo("context_engineering_is_the_way_to_go");
    }

    private OpenAiChatToGeminiRequestConverter converter(GeminiSettingsResolver resolver) {
        GeminiSchemaCleaner schemaCleaner = new GeminiSchemaCleaner(objectMapper);
        GeminiThinkingConfigAdapter thinkingAdapter = new GeminiThinkingConfigAdapter(resolver);
        GeminiGenerationConfigMapper generationMapper = new GeminiGenerationConfigMapper(
                resolver, schemaCleaner, thinkingAdapter);
        GeminiMediaResolver mediaResolver = new GeminiMediaResolver(mock(SsrfProtectedRemoteContentClient.class));
        return new OpenAiChatToGeminiRequestConverter(objectMapper, resolver, generationMapper, schemaCleaner,
                mediaResolver, new GeminiThoughtSignatureService(resolver));
    }

    private GeminiSettingsResolver settingsResolver() {
        return settingsResolver("""
                {"safety_settings":{"default":"OFF"},"supported_imagine_models":["gemini-image"]}
                """);
    }

    private GeminiSettingsResolver settingsResolver(String settings) {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("gemini")).thenReturn(Optional.of(settings));
        return new GeminiSettingsResolver(optionService, objectMapper);
    }
}
