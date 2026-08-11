package com.tingyao.ai.newapi.domain.log;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.web.dto.log.TokenLogView;
import com.tingyao.ai.newapi.web.dto.log.UsageLogView;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class UsageLogViewConverter {

    private final ObjectMapper objectMapper;

    public UsageLogViewConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public UsageLogView toAdminView(LogEntity logEntity) {
        // 管理端可见完整 other 扩展信息
        return toUsageLogView(logEntity, false);
    }

    public UsageLogView toUserView(LogEntity logEntity) {
        // 用户端必须剥离管理调试字段
        return toUsageLogView(logEntity, true);
    }

    public TokenLogView toTokenView(LogEntity logEntity) {
        UsageLogView usageLogView = toUsageLogView(logEntity, true);
        return new TokenLogView(
                usageLogView.getId(),
                usageLogView.getUserId(),
                usageLogView.getCreatedAt(),
                usageLogView.getType(),
                usageLogView.getContent(),
                usageLogView.getUsername(),
                usageLogView.getTokenName(),
                usageLogView.getModelName(),
                usageLogView.getQuota(),
                usageLogView.getPromptTokens(),
                usageLogView.getCompletionTokens(),
                usageLogView.getUseTime(),
                usageLogView.getStream(),
                usageLogView.getChannel(),
                usageLogView.getChannelName(),
                usageLogView.getTokenId(),
                usageLogView.getLogGroup(),
                usageLogView.getIp(),
                usageLogView.getRequestId(),
                usageLogView.getUpstreamRequestId(),
                usageLogView.getOther()
        );
    }

    private UsageLogView toUsageLogView(LogEntity logEntity, boolean userVisible) {
        // Go formatUserLogs 会清空 channel_name
        String channelName = userVisible ? "" : normalize(logEntity.getChannelName());
        String other = userVisible ? sanitizeOther(logEntity.getOther()) : logEntity.getOther();
        return new UsageLogView(
                logEntity.getId(),
                logEntity.getUserId(),
                logEntity.getCreatedAt(),
                logEntity.getType(),
                logEntity.getContent(),
                logEntity.getUsername(),
                logEntity.getTokenName(),
                logEntity.getModelName(),
                logEntity.getQuota(),
                logEntity.getPromptTokens(),
                logEntity.getCompletionTokens(),
                logEntity.getUseTime(),
                Boolean.TRUE.equals(logEntity.getIsStream()),
                logEntity.getChannelId(),
                channelName,
                logEntity.getTokenId(),
                logEntity.getLogGroup(),
                normalize(logEntity.getIp()),
                logEntity.getRequestId(),
                logEntity.getUpstreamRequestId(),
                other
        );
    }

    private String sanitizeOther(String other) {
        // 非法 JSON 保持原值，避免查询路径失败
        if (other == null || other.isBlank()) {
            return other;
        }

        try {
            Map<String, Object> otherMap = objectMapper.readValue(other, new TypeReference<LinkedHashMap<String, Object>>() {
            });
            // 三个字段仅管理员可见
            otherMap.remove("admin_info");
            otherMap.remove("audit_info");
            otherMap.remove("stream_status");
            return objectMapper.writeValueAsString(otherMap);
        } catch (JsonProcessingException exception) {
            return other;
        }
    }

    private String normalize(String value) {
        return value == null ? "" : value;
    }
}
