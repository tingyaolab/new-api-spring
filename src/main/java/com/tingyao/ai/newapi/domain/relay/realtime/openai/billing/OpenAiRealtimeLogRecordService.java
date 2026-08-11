package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.realtime.openai.model.OpenAiRealtimeUsage;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 在 Realtime 会话终止时写入一次聚合消费日志。 */
@Service
public class OpenAiRealtimeLogRecordService {

    private static final int LOG_TYPE_CONSUME = 2;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OpenAiRealtimeLogRecordService(LogRepository logRepository,
                                          UserRepository userRepository,
                                          ObjectMapper objectMapper,
                                          Clock clock) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public void record(RealtimeRouteContext routeContext, String requestId, OpenAiRealtimeUsage usage,
                       int quota, long latencyMillis, String closeReason) {
        if (!logRepository.isPersistenceAvailable() || routeContext == null) {
            return;
        }
        LogEntity logEntity = new LogEntity();
        UserEntity user = userRepository.findById(routeContext.getTokenContext().getUserId()).orElse(null);
        logEntity.setUserId(routeContext.getTokenContext().getUserId());
        logEntity.setTokenId(routeContext.getTokenContext().getTokenId());
        logEntity.setModelName(routeContext.getRequestModel());
        logEntity.setUsername(user == null ? null : user.getUsername());
        logEntity.setTokenName(routeContext.getTokenContext().getTokenName());
        logEntity.setChannelId(routeContext.getSelectedChannel().getId());
        logEntity.setType(LOG_TYPE_CONSUME);
        logEntity.setContent("Realtime relay completed");
        logEntity.setQuota(Math.max(0, quota));
        logEntity.setPromptTokens(safeAdd(usage.getInputTextTokens(), usage.getInputAudioTokens()));
        logEntity.setCompletionTokens(safeAdd(usage.getOutputTextTokens(), usage.getOutputAudioTokens()));
        logEntity.setUseTime(safeLatency(latencyMillis));
        logEntity.setIsStream(true);
        logEntity.setLogGroup(routeContext.getEffectiveGroup());
        logEntity.setRequestId(requestId);
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logEntity.setOther(buildOther(routeContext, usage, closeReason));
        logRepository.insert(logEntity);
    }

    private String buildOther(RealtimeRouteContext routeContext, OpenAiRealtimeUsage usage, String closeReason) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("realtime", true);
            other.put("upstream_model", routeContext.getUpstreamModel());
            other.put("audio_input", usage.getInputAudioTokens());
            other.put("audio_output", usage.getOutputAudioTokens());
            other.put("text_input", usage.getInputTextTokens());
            other.put("text_output", usage.getOutputTextTokens());
            other.put("close_reason", closeReason);
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private int safeLatency(long latencyMillis) {
        if (latencyMillis <= 0L) {
            return 0;
        }
        return latencyMillis > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) latencyMillis;
    }

    private int safeAdd(int left, int right) {
        long value = (long) left + right;
        return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
    }
}
