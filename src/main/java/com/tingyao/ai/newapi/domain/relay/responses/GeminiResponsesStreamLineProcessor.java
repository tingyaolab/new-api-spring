package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.stream.RelayStreamContextAwareProcessor;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import java.time.Instant;
import java.util.UUID;

/** 将 Gemini SSE 增量转换为 OpenAI Responses SSE，并保留最终结算用量。 */
public class GeminiResponsesStreamLineProcessor implements RelayStreamContextAwareProcessor {

    private final ObjectMapper objectMapper;
    private String responseId;
    private String model;
    private RelayUsageSnapshot latestUsage;
    private boolean geminiPayloadReceived;
    private boolean responseStarted;

    public GeminiResponsesStreamLineProcessor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void initialize(RelayContext relayContext) {
        responseId = "resp_" + UUID.randomUUID().toString().replace("-", "");
        model = relayContext.getUpstreamModel();
    }

    @Override
    public RelayStreamProcessedLine process(String upstreamLine) {
        String payload = extractPayload(upstreamLine);
        if (payload == null || payload.isBlank()) {
            return RelayStreamProcessedLine.suppress();
        }
        if ("[DONE]".equals(payload)) {
            return RelayStreamProcessedLine.forward("data: [DONE]\n\n", null);
        }
        try {
            JsonNode gemini = objectMapper.readTree(payload);
            if (!gemini.has("candidates") && !gemini.has("usageMetadata")) {
                return RelayStreamProcessedLine.forward(upstreamLine + "\n\n", extractResponsesUsage(gemini));
            }
            geminiPayloadReceived = true;
            latestUsage = extractUsage(gemini.path("usageMetadata"), latestUsage);
            String delta = collectText(gemini.path("candidates"));
            if (delta.isEmpty()) {
                return RelayStreamProcessedLine.suppress();
            }
            ObjectNode event = objectMapper.createObjectNode();
            event.put("type", "response.output_text.delta");
            event.put("response_id", responseId);
            event.put("output_index", 0);
            event.put("content_index", 0);
            event.put("delta", delta);
            return RelayStreamProcessedLine.forward(startResponseIfNeeded() + "data: "
                    + objectMapper.writeValueAsString(event) + "\n\n", latestUsage);
        } catch (Exception exception) {
            return RelayStreamProcessedLine.suppress();
        }
    }

    @Override
    public RelayStreamProcessedLine finish() {
        if (!geminiPayloadReceived) {
            return RelayStreamProcessedLine.suppress();
        }
        try {
            ObjectNode response = objectMapper.createObjectNode();
            response.put("id", responseId);
            response.put("object", "response");
            response.put("created_at", Instant.now().getEpochSecond());
            response.put("status", "completed");
            response.put("model", model == null ? "" : model);
            if (latestUsage != null) {
                ObjectNode usage = response.putObject("usage");
                usage.put("input_tokens", latestUsage.getPromptTokens());
                usage.put("output_tokens", latestUsage.getCompletionTokens());
                usage.put("total_tokens", latestUsage.getTotalTokens());
            }
            ObjectNode event = objectMapper.createObjectNode();
            event.put("type", "response.completed");
            event.set("response", response);
            return RelayStreamProcessedLine.forward("data: " + objectMapper.writeValueAsString(event) + "\n\n", latestUsage);
        } catch (Exception exception) {
            return RelayStreamProcessedLine.suppress();
        }
    }

    private String extractPayload(String line) {
        if (line == null || !line.trim().startsWith("data:")) {
            return null;
        }
        return line.trim().substring(5).trim();
    }

    private String startResponseIfNeeded() throws Exception {
        if (responseStarted) {
            return "";
        }
        responseStarted = true;
        ObjectNode response = objectMapper.createObjectNode();
        response.put("id", responseId);
        response.put("object", "response");
        response.put("created_at", Instant.now().getEpochSecond());
        response.put("status", "in_progress");
        response.put("model", model == null ? "" : model);
        ObjectNode event = objectMapper.createObjectNode();
        event.put("type", "response.created");
        event.set("response", response);
        return "data: " + objectMapper.writeValueAsString(event) + "\n\n";
    }

    private String collectText(JsonNode candidates) {
        StringBuilder text = new StringBuilder();
        for (JsonNode candidate : candidates) {
            for (JsonNode part : candidate.path("content").path("parts")) {
                if (!part.path("thought").asBoolean(false)) {
                    text.append(part.path("text").asText());
                }
            }
        }
        return text.toString();
    }

    private RelayUsageSnapshot extractUsage(JsonNode usage, RelayUsageSnapshot currentUsage) {
        if (!usage.isObject()) {
            return currentUsage;
        }
        int prompt = usage.path("promptTokenCount").asInt() + usage.path("toolUsePromptTokenCount").asInt();
        int completion = usage.path("candidatesTokenCount").asInt() + usage.path("thoughtsTokenCount").asInt();
        int total = usage.path("totalTokenCount").asInt();
        if (prompt == 0 && completion == 0 && total == 0) {
            return currentUsage;
        }
        if (total == 0) {
            total = prompt + completion;
        }
        return new RelayUsageSnapshot(prompt, completion, total, usage.path("cachedContentTokenCount").asInt(),
                0, 0, 0, 0, 0, 0, "gemini", null);
    }

    private RelayUsageSnapshot extractResponsesUsage(JsonNode event) {
        JsonNode usage = event.path("response").path("usage");
        if (!usage.isObject()) {
            usage = event.path("usage");
        }
        if (!usage.isObject()) {
            return null;
        }
        int input = usage.path("input_tokens").asInt();
        int output = usage.path("output_tokens").asInt();
        int total = usage.path("total_tokens").asInt(input + output);
        return new RelayUsageSnapshot(input, output, total,
                usage.path("input_tokens_details").path("cached_tokens").asInt(),
                0, 0, 0, 0, 0, 0, "responses", null);
    }
}
