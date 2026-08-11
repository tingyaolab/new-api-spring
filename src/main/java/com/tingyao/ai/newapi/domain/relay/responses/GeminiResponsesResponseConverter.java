package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.GeminiToOpenAiChatResponseConverter;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 将 Gemini 非流式结果封装为 OpenAI Responses 响应。 */
@Component
public class GeminiResponsesResponseConverter {

    private final ObjectMapper objectMapper;
    private final GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter;

    public GeminiResponsesResponseConverter(ObjectMapper objectMapper,
                                            GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter) {
        this.objectMapper = objectMapper;
        this.geminiToOpenAiChatResponseConverter = geminiToOpenAiChatResponseConverter;
    }

    public RelayHttpResponse convert(RelayContext relayContext, RelayHttpResponse geminiResponse) {
        if (!geminiResponse.getStatusCode().is2xxSuccessful()) {
            return geminiResponse;
        }
        RelayHttpResponse chatResponse = geminiToOpenAiChatResponseConverter.convert(relayContext, geminiResponse);
        try {
            JsonNode chat = objectMapper.readTree(chatResponse.getBody());
            ObjectNode response = objectMapper.createObjectNode();
            response.put("id", "resp_" + UUID.randomUUID().toString().replace("-", ""));
            response.put("object", "response");
            response.put("created_at", Instant.now().getEpochSecond());
            response.put("status", "completed");
            response.put("model", chat.path("model").asText(relayContext.getUpstreamModel()));
            ArrayNode output = response.putArray("output");
            JsonNode message = chat.path("choices").path(0).path("message");
            ObjectNode item = output.addObject();
            item.put("type", "message");
            item.put("id", "msg_" + UUID.randomUUID().toString().replace("-", ""));
            item.put("status", "completed");
            item.put("role", "assistant");
            ArrayNode content = item.putArray("content");
            content.addObject().put("type", "output_text").put("text", message.path("content").asText()).putArray("annotations");
            appendFunctionCalls(message.path("tool_calls"), output);
            response.set("usage", convertUsage(chat.path("usage")));
            return new RelayHttpResponse(chatResponse.getStatusCode(), chatResponse.getHeaders(),
                    objectMapper.writeValueAsString(response), null, chatResponse.getUsageBody(), chatResponse.getUpstreamRequestId());
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Gemini responses conversion failed");
        }
    }

    private void appendFunctionCalls(JsonNode toolCalls, ArrayNode output) {
        if (!toolCalls.isArray()) {
            return;
        }
        for (JsonNode toolCall : toolCalls) {
            ObjectNode item = output.addObject();
            item.put("type", "function_call");
            item.put("id", toolCall.path("id").asText());
            item.put("call_id", toolCall.path("id").asText());
            item.put("name", toolCall.path("function").path("name").asText());
            item.put("arguments", toolCall.path("function").path("arguments").asText("{}"));
            item.put("status", "completed");
        }
    }

    private ObjectNode convertUsage(JsonNode chatUsage) {
        ObjectNode usage = objectMapper.createObjectNode();
        usage.put("input_tokens", chatUsage.path("prompt_tokens").asInt());
        usage.put("output_tokens", chatUsage.path("completion_tokens").asInt());
        usage.put("total_tokens", chatUsage.path("total_tokens").asInt());
        int cached = chatUsage.path("prompt_tokens_details").path("cached_tokens").asInt();
        usage.putObject("input_tokens_details").put("cached_tokens", cached);
        int reasoning = chatUsage.path("completion_tokens_details").path("reasoning_tokens").asInt();
        usage.putObject("output_tokens_details").put("reasoning_tokens", reasoning);
        return usage;
    }
}
