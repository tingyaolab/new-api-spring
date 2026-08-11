package com.tingyao.ai.newapi.domain.channel.disable;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 渠道运行时治理服务（自动禁用主入口）
 * 对齐 Go service/channel.go DisableChannel + model/channel.go UpdateChannelStatus 单 key 分支
 * 多 key 渠道仅禁用当前失败 key；全部 key 不可用时再禁用整个渠道。
 */
@Service
public class ChannelRuntimeGovernanceService {

    private static final Logger log = LoggerFactory.getLogger(ChannelRuntimeGovernanceService.class);

    /** otherInfo 中记录自动禁用原因的字段名，与 Go 端 `status_reason` 保持一致 */
    private static final String OTHER_INFO_STATUS_REASON = "status_reason";
    /** otherInfo 中记录禁用时间戳的字段名，与 Go 端 `status_time` 保持一致（秒级） */
    private static final String OTHER_INFO_STATUS_TIME = "status_time";

    private final ChannelErrorClassifier channelErrorClassifier;
    private final ChannelRepository channelRepository;
    private final ChannelAbilityService channelAbilityService;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final RootNotifier rootNotifier;
    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;

    public ChannelRuntimeGovernanceService(ChannelErrorClassifier channelErrorClassifier,
                                           ChannelRepository channelRepository,
                                           ChannelAbilityService channelAbilityService,
                                           ChannelCacheRefreshService channelCacheRefreshService,
                                           RootNotifier rootNotifier,
                                           ObjectMapper objectMapper,
                                           ChannelKeyRuntimeService channelKeyRuntimeService) {
        this.channelErrorClassifier = channelErrorClassifier;
        this.channelRepository = channelRepository;
        this.channelAbilityService = channelAbilityService;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.rootNotifier = rootNotifier;
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
    }

    /**
     * 处理渠道错误：判定 + 自动禁用 + 通知
     * 对齐 Go controller/relay.go processChannelError（外层已保证异步调度）
     */
    public void handleChannelError(ChannelDisableContext context, String reason) {
        if (context == null || context.getChannelId() == null) {
            return;
        }
        if (!channelErrorClassifier.shouldDisable(context)) {
            return;
        }
        boolean disabled = doDisableChannel(context, reason);
        if (disabled) {
            notifyRootDisabled(context, reason);
        }
    }

    /** 余额耗尽只由渠道 auto_ban 控制，不复用受全局开关影响的错误分类器。 */
    public void disableForInsufficientBalance(ChannelEntity channel) {
        if (channel == null || channel.getId() == null || !Integer.valueOf(1).equals(channel.getAutoBan())) {
            return;
        }
        ChannelDisableContext context = ChannelDisableContext.builder()
                .channelId(channel.getId())
                .channelType(channel.getType())
                .channelName(channel.getName())
                .multiKey(false)
                .autoBan(true)
                .build();
        boolean disabled = doDisableChannel(context, "余额不足");
        if (disabled) {
            notifyRootDisabled(context, "余额不足");
        }
    }

    /**
     * 单 key 分支直接禁用渠道；多 key 分支先更新当前 key 状态。
     */
    private boolean doDisableChannel(ChannelDisableContext context, String reason) {
        Integer channelId = context.getChannelId();
        ChannelEntity channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            log.warn("Auto disable skipped, channel not found, channelId={}", channelId);
            return false;
        }
        if (!context.isMultiKey() && Integer.valueOf(ChannelConstants.STATUS_AUTO_DISABLED).equals(channel.getStatus())) {
            return false;
        }
        if (context.isMultiKey()) {
            if (!channelKeyRuntimeService.disableSelectedKey(channel, context.getUsingKey(), reason)) {
                log.warn("Auto disable multi-key skipped, selected key not found, channelId={}", channelId);
                return false;
            }
            if (channelKeyRuntimeService.hasEnabledKey(channel)) {
                channelCacheRefreshService.refresh();
                log.info("Multi-key channel key auto disabled, channelId={}, keyIndex=masked", channelId);
                return true;
            }
        }

        String updatedOtherInfo = mergeStatusReasonIntoOtherInfo(channel.getOtherInfo(), reason);
        boolean changed = channelRepository.updateStatusAndOtherInfo(
                channelId,
                ChannelConstants.STATUS_AUTO_DISABLED,
                updatedOtherInfo);
        if (!changed) {
            log.warn("Auto disable persisted no rows, channelId={}", channelId);
            return false;
        }

        // 状态变更后同步 ability 表 + 本地渠道缓存，避免后续路由继续选中被禁通道
        channel.setStatus(ChannelConstants.STATUS_AUTO_DISABLED);
        channel.setOtherInfo(updatedOtherInfo);
        try {
            channelAbilityService.rebuildChannelAbilities(channel);
        } catch (RuntimeException exception) {
            log.warn("Rebuild ability status failed after auto disable, channelId={}, reason={}",
                    channelId, exception.getMessage());
        }
        try {
            channelCacheRefreshService.refresh();
        } catch (RuntimeException exception) {
            log.warn("Channel cache refresh failed after auto disable, channelId={}, reason={}",
                    channelId, exception.getMessage());
        }
        log.info("Channel auto disabled, channelId={}, channelName={}, statusCode={}, errorType={}, reason={}",
                channelId,
                context.getChannelName(),
                context.getUpstreamStatusCode(),
                context.getUpstreamErrorType(),
                reason);
        return true;
    }

    private String mergeStatusReasonIntoOtherInfo(String currentOtherInfo, String reason) {
        Map<String, Object> otherInfo = readOtherInfo(currentOtherInfo);
        otherInfo.put(OTHER_INFO_STATUS_REASON, reason == null ? "" : reason);
        otherInfo.put(OTHER_INFO_STATUS_TIME, Instant.now().getEpochSecond());
        try {
            return objectMapper.writeValueAsString(otherInfo);
        } catch (Exception exception) {
            log.warn("Serialize otherInfo failed, fallback to reason-only, reason={}", exception.getMessage());
            return "{\"" + OTHER_INFO_STATUS_REASON + "\":\""
                    + escapeJsonString(reason) + "\","
                    + "\"" + OTHER_INFO_STATUS_TIME + "\":" + Instant.now().getEpochSecond() + "}";
        }
    }

    private Map<String, Object> readOtherInfo(String currentOtherInfo) {
        if (currentOtherInfo == null || currentOtherInfo.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(currentOtherInfo,
                    new TypeReference<Map<String, Object>>() {});
            return parsed == null ? new LinkedHashMap<>() : new LinkedHashMap<>(parsed);
        } catch (Exception exception) {
            log.warn("Parse otherInfo failed, reset to empty map, reason={}", exception.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private String escapeJsonString(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private void notifyRootDisabled(ChannelDisableContext context, String reason) {
        String subject = "Channel #" + context.getChannelId() + " auto disabled";
        String content = "Channel auto disabled"
                + ", channelId=" + context.getChannelId()
                + ", channelName=" + context.getChannelName()
                + ", statusCode=" + context.getUpstreamStatusCode()
                + ", errorType=" + context.getUpstreamErrorType()
                + ", reason=" + reason;
        rootNotifier.notifyRoot(ChannelNotificationType.forStatus(
                context.getChannelId(), ChannelConstants.STATUS_AUTO_DISABLED), subject, content);
    }
}
