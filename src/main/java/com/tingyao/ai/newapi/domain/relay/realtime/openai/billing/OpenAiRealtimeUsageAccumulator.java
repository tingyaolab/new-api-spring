package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.OpenAiRealtimeUsage;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 解析 beta 与 GA Realtime 事件，并维护当前 response 的本地 usage 估算。 */
public class OpenAiRealtimeUsageAccumulator {

    private static final Logger log = LoggerFactory.getLogger(OpenAiRealtimeUsageAccumulator.class);
    private static final int TEXT_CHARS_PER_TOKEN = 4;

    private final ObjectMapper objectMapper;
    private OpenAiRealtimeUsage localUsage = OpenAiRealtimeUsage.empty();
    private String inputAudioFormat = "pcm16";
    private String outputAudioFormat = "pcm16";
    private JsonNode tools;
    private int completedResponses;

    public OpenAiRealtimeUsageAccumulator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public synchronized void recordClientEvent(String payload) {
        JsonNode event = read(payload);
        if (event == null) {
            return;
        }
        String type = event.path("type").asText();
        if ("session.update".equals(type)) {
            updateFormats(event.path("session"));
            addInputText(event.path("session").path("instructions").asText(""));
            JsonNode updatedTools = event.path("session").path("tools");
            if (updatedTools.isArray()) {
                tools = updatedTools.deepCopy();
            }
        } else if ("input_audio_buffer.append".equals(type)) {
            addInputAudio(event.path("audio").asText(""));
        }
    }

    /** 返回 response.done 应立即扣费的 usage；上游 usage 存在时覆盖本地估算。 */
    public synchronized OpenAiRealtimeUsage recordUpstreamEvent(String payload) {
        JsonNode event = read(payload);
        if (event == null) {
            return null;
        }
        String type = event.path("type").asText();
        if ("session.created".equals(type) || "session.updated".equals(type)) {
            updateFormats(event.path("session"));
        } else if (isOutputAudioDelta(type)) {
            addOutputAudio(event.path("delta").asText(""));
        } else if (isOutputTextDelta(type)) {
            addOutputText(event.path("delta").asText(""));
        } else if ("conversation.item.created".equals(type)) {
            addConversationItem(event.path("item"));
        }
        if (!"response.done".equals(type)) {
            return null;
        }
        if (completedResponses > 0) {
            addToolTokens();
        }
        completedResponses++;
        OpenAiRealtimeUsage upstreamUsage = readUpstreamUsage(event.path("response").path("usage"));
        if (upstreamUsage == null) {
            log.warn("Realtime response.done usage is missing, falling back to local estimate");
        }
        OpenAiRealtimeUsage chargeUsage = upstreamUsage == null ? localUsage : upstreamUsage;
        localUsage = OpenAiRealtimeUsage.empty();
        return chargeUsage;
    }

    public synchronized OpenAiRealtimeUsage drainPendingUsage() {
        OpenAiRealtimeUsage pending = localUsage;
        localUsage = OpenAiRealtimeUsage.empty();
        return pending;
    }

    private OpenAiRealtimeUsage readUpstreamUsage(JsonNode usage) {
        if (usage == null || !usage.isObject()) {
            return null;
        }
        int inputTokens = nonNegative(usage.path("input_tokens").asInt());
        int outputTokens = nonNegative(usage.path("output_tokens").asInt());
        JsonNode inputDetails = usage.path("input_token_details");
        JsonNode outputDetails = usage.path("output_token_details");
        int inputAudio = nonNegative(inputDetails.path("audio_tokens").asInt());
        int outputAudio = nonNegative(outputDetails.path("audio_tokens").asInt());
        int inputText = inputDetails.has("text_tokens")
                ? nonNegative(inputDetails.path("text_tokens").asInt()) : Math.max(0, inputTokens - inputAudio);
        int outputText = outputDetails.has("text_tokens")
                ? nonNegative(outputDetails.path("text_tokens").asInt()) : Math.max(0, outputTokens - outputAudio);
        return new OpenAiRealtimeUsage(inputText, outputText, inputAudio, outputAudio);
    }

    private void addConversationItem(JsonNode item) {
        JsonNode content = item.path("content");
        if (!content.isArray()) {
            return;
        }
        for (JsonNode part : content) {
            String type = part.path("type").asText();
            if ("input_text".equals(type) || "text".equals(type)) {
                addInputText(part.path("text").asText(""));
            }
        }
    }

    private void addToolTokens() {
        if (tools == null || !tools.isArray()) {
            return;
        }
        long toolTokens = 0L;
        for (JsonNode tool : tools) {
            toolTokens += 8 + estimateText(tool.toString());
        }
        int safeToolTokens = toolTokens > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) toolTokens;
        localUsage = localUsage.add(new OpenAiRealtimeUsage(safeToolTokens, 0, 0, 0));
    }

    private void updateFormats(JsonNode session) {
        String legacyInput = session.path("input_audio_format").asText("");
        String legacyOutput = session.path("output_audio_format").asText("");
        String gaInput = session.path("audio").path("input").path("format").path("type").asText("");
        String gaOutput = session.path("audio").path("output").path("format").path("type").asText("");
        inputAudioFormat = firstNonBlank(gaInput, legacyInput, inputAudioFormat);
        outputAudioFormat = firstNonBlank(gaOutput, legacyOutput, outputAudioFormat);
    }

    private boolean isOutputAudioDelta(String type) {
        return "response.audio.delta".equals(type) || "response.output_audio.delta".equals(type);
    }

    private boolean isOutputTextDelta(String type) {
        return "response.audio_transcript.delta".equals(type)
                || "response.output_audio_transcript.delta".equals(type)
                || "response.output_text.delta".equals(type)
                || "response.function_call_arguments.delta".equals(type);
    }

    private void addInputText(String value) {
        localUsage = localUsage.add(new OpenAiRealtimeUsage(estimateText(value), 0, 0, 0));
    }

    private void addOutputText(String value) {
        localUsage = localUsage.add(new OpenAiRealtimeUsage(0, estimateText(value), 0, 0));
    }

    private void addInputAudio(String base64) {
        localUsage = localUsage.add(new OpenAiRealtimeUsage(0, 0,
                estimateAudio(base64, inputAudioFormat, true), 0));
    }

    private void addOutputAudio(String base64) {
        localUsage = localUsage.add(new OpenAiRealtimeUsage(0, 0, 0,
                estimateAudio(base64, outputAudioFormat, false)));
    }

    private int estimateText(String value) {
        if (value == null || value.isBlank()) {
            return 0;
        }
        return Math.max(1, (value.length() + TEXT_CHARS_PER_TOKEN - 1) / TEXT_CHARS_PER_TOKEN);
    }

    private int estimateAudio(String base64, String format, boolean input) {
        if (base64 == null || base64.isBlank()) {
            return 0;
        }
        try {
            int bytes = Base64.getDecoder().decode(base64.getBytes(StandardCharsets.US_ASCII)).length;
            boolean g711 = format != null && format.toLowerCase().contains("g711");
            int bytesPerSecond = g711 ? 8_000 : 48_000;
            double durationSeconds = bytes / (double) bytesPerSecond;
            double tokens = input
                    ? durationSeconds / 60.0D * 100.0D / 0.06D
                    : durationSeconds / 60.0D * 200.0D / 0.24D;
            return tokens >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0.0D, tokens);
        } catch (IllegalArgumentException exception) {
            return 0;
        }
    }

    private JsonNode read(String payload) {
        try {
            return payload == null || payload.isBlank() ? null : objectMapper.readTree(payload);
        } catch (Exception exception) {
            return null;
        }
    }

    private int nonNegative(int value) {
        return Math.max(0, value);
    }

    private String firstNonBlank(String first, String second, String fallback) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        if (second != null && !second.isBlank()) {
            return second;
        }
        return fallback;
    }
}
