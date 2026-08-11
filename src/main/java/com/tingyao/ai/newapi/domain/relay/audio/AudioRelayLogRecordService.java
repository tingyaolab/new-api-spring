package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingLogMetadataAppender;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
@Service
public class AudioRelayLogRecordService {

    private static final int LOG_TYPE_CONSUME = 2;
    private static final int LOG_TYPE_ERROR = 5;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final BillingLogMetadataAppender billingLogMetadataAppender;

    public AudioRelayLogRecordService(LogRepository logRepository,
                                      UserRepository userRepository,
                                      ObjectMapper objectMapper,
                                      Clock clock,
                                      BillingLogMetadataAppender billingLogMetadataAppender) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.billingLogMetadataAppender = billingLogMetadataAppender;
    }

    public void recordConsume(AudioRelayContext audioRelayContext,
                              AudioRelayUsageSnapshot usageSnapshot,
                              int quota,
                              long latencyMillis) {
        if (!logRepository.isPersistenceAvailable() || audioRelayContext == null) {
            return;
        }
        LogEntity logEntity = baseLog(audioRelayContext, LOG_TYPE_CONSUME, latencyMillis);
        logEntity.setContent("Audio relay completed");
        logEntity.setQuota(quota);
        logEntity.setPromptTokens(usageSnapshot == null ? 0 : usageSnapshot.getInputTextTokens() + usageSnapshot.getInputAudioTokens());
        logEntity.setCompletionTokens(usageSnapshot == null ? 0 : usageSnapshot.getOutputTextTokens() + usageSnapshot.getOutputAudioTokens());
        logEntity.setOther(buildOtherJson(audioRelayContext, usageSnapshot));
        logRepository.insert(logEntity);
    }

    public void recordError(AudioRelayContext audioRelayContext, int upstreamStatus, String content, long latencyMillis) {
        if (!logRepository.isPersistenceAvailable() || audioRelayContext == null) {
            return;
        }
        LogEntity logEntity = baseLog(audioRelayContext, LOG_TYPE_ERROR, latencyMillis);
        logEntity.setContent(content == null || content.isBlank() ? "Audio relay failed" : content);
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setOther(buildErrorOtherJson(audioRelayContext, upstreamStatus));
        logRepository.insert(logEntity);
    }

    private LogEntity baseLog(AudioRelayContext audioRelayContext, int type, long latencyMillis) {
        LogEntity logEntity = new LogEntity();
        UserEntity userEntity = userRepository.findById(audioRelayContext.getTokenContext().getUserId()).orElse(null);
        logEntity.setUserId(audioRelayContext.getTokenContext().getUserId());
        logEntity.setTokenId(audioRelayContext.getTokenContext().getTokenId());
        logEntity.setModelName(audioRelayContext.getRequestModel());
        logEntity.setUsername(userEntity == null ? null : userEntity.getUsername());
        logEntity.setTokenName(audioRelayContext.getTokenContext().getTokenName());
        logEntity.setChannelId(audioRelayContext.getSelectedChannel().getId());
        logEntity.setType(type);
        logEntity.setUseTime(safeLatencyMillis(latencyMillis));
        logEntity.setIsStream(false);
        logEntity.setLogGroup(audioRelayContext.getEffectiveGroup());
        logEntity.setRequestId(RequestContextHolder.getRequestId());
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        return logEntity;
    }

    private String buildOtherJson(AudioRelayContext audioRelayContext, AudioRelayUsageSnapshot usageSnapshot) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("audio", true);
            other.put("mode", audioRelayContext.getValidatedRequest().getRelayMode().name().toLowerCase());
            other.put("upstream_model", audioRelayContext.getUpstreamModel());
            if (usageSnapshot != null) {
                other.put("audio_input", usageSnapshot.getInputAudioTokens());
                other.put("audio_output", usageSnapshot.getOutputAudioTokens());
                other.put("text_input", usageSnapshot.getInputTextTokens());
                other.put("text_output", usageSnapshot.getOutputTextTokens());
            }
            billingLogMetadataAppender.append(other, audioRelayContext.getBillingSession());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private String buildErrorOtherJson(AudioRelayContext audioRelayContext, int upstreamStatus) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("audio", true);
            other.put("mode", audioRelayContext.getValidatedRequest().getRelayMode().name().toLowerCase());
            other.put("upstream_status", upstreamStatus);
            other.put("upstream_model", audioRelayContext.getUpstreamModel());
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
