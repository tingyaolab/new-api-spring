package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.test.model.ChannelTestUsage;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ChannelTestLogRecordService {

    private static final int LOG_TYPE_CONSUME = 2;
    private static final int LOG_TYPE_ERROR = 5;

    private final LogRepository logRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final ChannelTestQuotaCalculator channelTestQuotaCalculator;
    private final TokenHashService tokenHashService;

    public ChannelTestLogRecordService(LogRepository logRepository,
                                       ObjectMapper objectMapper,
                                       Clock clock,
                                       ChannelTestQuotaCalculator channelTestQuotaCalculator,
                                       TokenHashService tokenHashService) {
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.channelTestQuotaCalculator = channelTestQuotaCalculator;
        this.tokenHashService = tokenHashService;
    }

    /** 记录渠道测试日志；结算额度仅用于日志，不扣用户余额。 */
    public void record(ChannelEntity channel,
                       String testModel,
                       boolean stream,
                       ChannelTestClientResult clientResult,
                       ChannelTestOutcome outcome) {
        if (!logRepository.isPersistenceAvailable() || channel == null || outcome == null) {
            return;
        }
        ChannelTestUsage usage = extractUsage(clientResult == null ? null : clientResult.getBody(), stream);

        LogEntity logEntity = new LogEntity();
        logEntity.setModelName(testModel);
        logEntity.setTokenName("Channel test");
        logEntity.setChannelId(channel.getId());
        logEntity.setType(outcome.isSuccess() ? LOG_TYPE_CONSUME : LOG_TYPE_ERROR);
        logEntity.setContent(outcome.isSuccess() ? "Channel test succeeded" : "Channel test failed: " + outcome.getMessage());
        int settledQuota = outcome.isSuccess()
                ? channelTestQuotaCalculator.calculate(
                testModel, usage.getPromptTokens(), usage.getCompletionTokens())
                : 0;
        logEntity.setQuota(settledQuota);
        logEntity.setPromptTokens(usage.getPromptTokens());
        logEntity.setCompletionTokens(usage.getCompletionTokens());
        logEntity.setUseTime(safeLatencyMillis(outcome.getTimeMs()));
        logEntity.setIsStream(stream);
        logEntity.setOther(buildOtherJson(channel, clientResult, outcome, usage, settledQuota));
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }

    private ChannelTestUsage extractUsage(String responseBody, boolean stream) {
        if (responseBody == null || responseBody.isBlank()) {
            return ChannelTestUsage.empty();
        }
        if (stream) {
            return extractStreamUsage(responseBody);
        }
        try {
            return extractUsage(objectMapper.readTree(responseBody));
        } catch (Exception exception) {
            return ChannelTestUsage.empty();
        }
    }

    private ChannelTestUsage extractStreamUsage(String responseBody) {
        ChannelTestUsage latest = ChannelTestUsage.empty();
        for (String line : responseBody.split("\\R")) {
            String trimmed = line == null ? "" : line.trim();
            if (!trimmed.startsWith("data:")) {
                continue;
            }
            String payload = trimmed.substring("data:".length()).trim();
            if (payload.isEmpty() || "[DONE]".equals(payload)) {
                continue;
            }
            try {
                ChannelTestUsage candidate = extractUsage(objectMapper.readTree(payload));
                if (!candidate.isEmpty()) {
                    latest = candidate;
                }
            } catch (Exception ignored) {
                // 非 JSON SSE 片段由成功校验链路处理。
            }
        }
        return latest;
    }

    private ChannelTestUsage extractUsage(JsonNode root) {
        if (root == null || root.isMissingNode() || root.isNull()) {
            return ChannelTestUsage.empty();
        }
        JsonNode usage = root.path("usage");
        if (usage.isMissingNode() || usage.isNull()) {
            usage = root.path("usageMetadata");
        }
        if (usage.isMissingNode() || usage.isNull()) {
            return ChannelTestUsage.empty();
        }
        int promptTokens = firstInt(usage, "prompt_tokens", "input_tokens", "promptTokenCount");
        int completionTokens = firstInt(usage, "completion_tokens", "output_tokens", "candidatesTokenCount");
        int totalTokens = firstInt(usage, "total_tokens", "totalTokenCount");
        if (completionTokens == 0 && totalTokens > promptTokens) {
            completionTokens = totalTokens - promptTokens;
        }
        return new ChannelTestUsage(promptTokens, completionTokens, totalTokens);
    }

    private int firstInt(JsonNode usage, String... fieldNames) {
        for (String fieldName : fieldNames) {
            JsonNode value = usage.get(fieldName);
            if (value != null && value.canConvertToInt()) {
                return value.intValue();
            }
        }
        return 0;
    }

    private String buildOtherJson(ChannelEntity channel,
                                  ChannelTestClientResult clientResult,
                                  ChannelTestOutcome outcome,
                                  ChannelTestUsage usage,
                                  int settledQuota) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("channel_test", true);
            other.put("success", outcome.isSuccess());
            other.put("channel_type", channel.getType());
            other.put("quota_charged", false);
            other.put("settled_quota", settledQuota);
            if (clientResult != null && !clientResult.isLocalError()) {
                other.put("upstream_status", clientResult.getStatusCode());
            }
            if (outcome.getErrorCode() != null) {
                other.put("error_code", outcome.getErrorCode());
            }
            if (clientResult != null && clientResult.getUsingKey() != null
                    && !clientResult.getUsingKey().isBlank()) {
                String keyHash = tokenHashService.hashNormalizedKey(clientResult.getUsingKey());
                other.put("using_key_fingerprint", keyHash.substring(0, 12));
            }
            if (!usage.isEmpty()) {
                other.put("total_tokens", usage.getTotalTokens());
            }
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private int safeLatencyMillis(long latencyMillis) {
        if (latencyMillis <= 0) {
            return 0;
        }
        return latencyMillis > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) latencyMillis;
    }

}
