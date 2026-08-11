package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingLogMetadataAppender;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.log.RelayParamOverrideLogMetadataAppender;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 写入与 Go 图像消费记录字段一致的系统日志。 */
@Service
public class ImageRelayLogRecordService {

    private static final int LOG_TYPE_CONSUME = 2;
    private static final int LOG_TYPE_ERROR = 5;

    private final LogRepository logRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final BillingLogMetadataAppender billingLogMetadataAppender;
    private final RelayParamOverrideLogMetadataAppender paramOverrideLogMetadataAppender;

    public ImageRelayLogRecordService(LogRepository logRepository,
                                      UserRepository userRepository,
                                      ObjectMapper objectMapper,
                                      Clock clock,
                                      BillingLogMetadataAppender billingLogMetadataAppender,
                                      RelayParamOverrideLogMetadataAppender paramOverrideLogMetadataAppender) {
        this.logRepository = logRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.billingLogMetadataAppender = billingLogMetadataAppender;
        this.paramOverrideLogMetadataAppender = paramOverrideLogMetadataAppender;
    }

    public void recordConsume(ImageRelayContext imageRelayContext,
                              ImageRelayUsageSnapshot usageSnapshot,
                              int quota,
                              long latencyMillis) {
        if (!logRepository.isPersistenceAvailable() || imageRelayContext == null) {
            return;
        }
        LogEntity logEntity = baseLog(imageRelayContext, LOG_TYPE_CONSUME, latencyMillis);
        // 不写入 prompt，防止将用户图像描述保存到通用日志内容。
        logEntity.setContent("Image generation completed");
        logEntity.setQuota(quota);
        logEntity.setPromptTokens(usageSnapshot == null ? 0 : usageSnapshot.getPromptTokens());
        logEntity.setCompletionTokens(usageSnapshot == null ? 0 : usageSnapshot.getCompletionTokens());
        logEntity.setOther(buildConsumeOtherJson(imageRelayContext, usageSnapshot));
        logRepository.insert(logEntity);
    }

    public void recordError(ImageRelayContext imageRelayContext, int upstreamStatus, String content, long latencyMillis) {
        if (!logRepository.isPersistenceAvailable() || imageRelayContext == null) {
            return;
        }
        LogEntity logEntity = baseLog(imageRelayContext, LOG_TYPE_ERROR, latencyMillis);
        logEntity.setContent(content == null || content.isBlank() ? "Image generation failed" : content);
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setOther(buildErrorOtherJson(imageRelayContext, upstreamStatus));
        logRepository.insert(logEntity);
    }

    private LogEntity baseLog(ImageRelayContext imageRelayContext, int type, long latencyMillis) {
        LogEntity logEntity = new LogEntity();
        UserEntity userEntity = userRepository.findById(imageRelayContext.getTokenContext().getUserId()).orElse(null);
        logEntity.setUserId(imageRelayContext.getTokenContext().getUserId());
        logEntity.setTokenId(imageRelayContext.getTokenContext().getTokenId());
        logEntity.setModelName(imageRelayContext.getRequestModel());
        logEntity.setUsername(userEntity == null ? null : userEntity.getUsername());
        logEntity.setTokenName(imageRelayContext.getTokenContext().getTokenName());
        logEntity.setChannelId(imageRelayContext.getSelectedChannel().getId());
        logEntity.setType(type);
        logEntity.setUseTime(safeLatencyMillis(latencyMillis));
        logEntity.setIsStream(false);
        logEntity.setLogGroup(imageRelayContext.getEffectiveGroup());
        logEntity.setRequestId(RequestContextHolder.getRequestId());
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        return logEntity;
    }

    private String buildConsumeOtherJson(ImageRelayContext imageRelayContext, ImageRelayUsageSnapshot usageSnapshot) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("image_generation", true);
            other.put("size", normalizeOrDefault(imageRelayContext.getValidatedRequest().getRequest().getSize(), "1024x1024"));
            other.put("quality", normalizeOrDefault(imageRelayContext.getValidatedRequest().getRequest().getQuality(), "standard"));
            other.put("requested_n", imageRelayContext.getValidatedRequest().getRequest().getN());
            // generated_n 用于区分请求数量与 RAI 过滤后的实际输出。
            other.put("generated_n", usageSnapshot == null ? 0 : usageSnapshot.getGeneratedImageCount());
            other.put("upstream_model", imageRelayContext.getUpstreamModel());
            paramOverrideLogMetadataAppender.append(other, imageRelayContext.getParamOverrideAudit());
            billingLogMetadataAppender.append(other, imageRelayContext.getBillingSession());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private String buildErrorOtherJson(ImageRelayContext imageRelayContext, int upstreamStatus) {
        try {
            Map<String, Object> other = new LinkedHashMap<>();
            other.put("image_generation", true);
            other.put("upstream_status", upstreamStatus);
            other.put("upstream_model", imageRelayContext.getUpstreamModel());
            paramOverrideLogMetadataAppender.append(other, imageRelayContext.getParamOverrideAudit());
            return objectMapper.writeValueAsString(other);
        } catch (Exception exception) {
            return null;
        }
    }

    private String normalizeOrDefault(String value, String defaultValue) {
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    private int safeLatencyMillis(long latencyMillis) {
        if (latencyMillis <= 0) {
            return 0;
        }
        return latencyMillis > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) latencyMillis;
    }
}
