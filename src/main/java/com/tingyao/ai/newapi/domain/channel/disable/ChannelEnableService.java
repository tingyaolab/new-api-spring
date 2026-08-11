package com.tingyao.ai.newapi.domain.channel.disable;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 渠道自动恢复服务
 * 对齐 Go service/channel.go ShouldEnableChannel + EnableChannel
 * 触发点唯一：渠道测试成功；普通 Relay 请求成功不会触发
 */
@Service
public class ChannelEnableService {

    private static final Logger log = LoggerFactory.getLogger(ChannelEnableService.class);

    /** otherInfo 中记录恢复原因的字段名，Go 端固定写空串以清除禁用原因 */
    private static final String OTHER_INFO_STATUS_REASON = "status_reason";

    private final ChannelRepository channelRepository;
    private final ChannelAbilityService channelAbilityService;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final RootNotifier rootNotifier;
    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;

    public ChannelEnableService(ChannelRepository channelRepository,
                                ChannelAbilityService channelAbilityService,
                                ChannelCacheRefreshService channelCacheRefreshService,
                                RootNotifier rootNotifier,
                                OptionService optionService,
                                ObjectMapper objectMapper,
                                ChannelKeyRuntimeService channelKeyRuntimeService) {
        this.channelRepository = channelRepository;
        this.channelAbilityService = channelAbilityService;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.rootNotifier = rootNotifier;
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
    }

    /**
     * 判定是否应自动恢复通道
     * 对齐 Go ShouldEnableChannel(err, status)：
     *   AutomaticEnableChannelEnabled=true + err==nil + status==auto_disabled -> yes
     * 人工禁用（manually_disabled）不能被自动恢复
     */
    public boolean shouldEnable(Integer currentStatus, boolean testSucceeded) {
        if (!isAutomaticEnableEnabled()) {
            return false;
        }
        if (!testSucceeded) {
            return false;
        }
        return Integer.valueOf(ChannelConstants.STATUS_AUTO_DISABLED).equals(currentStatus);
    }

    /**
     * 通道测试成功后触发的自动恢复入口
     * 严格检查当前状态，避免竞争条件下把人工禁用的通道恢复
     */
    public boolean enableIfEligible(Integer channelId, boolean testSucceeded) {
        return enableIfEligible(channelId, null, testSucceeded);
    }

    public boolean enableIfEligible(Integer channelId, String usingKey, boolean testSucceeded) {
        if (channelId == null) {
            return false;
        }
        ChannelEntity channel = channelRepository.findById(channelId).orElse(null);
        if (channel == null) {
            log.warn("Auto enable skipped, channel not found, channelId={}", channelId);
            return false;
        }
        if (!shouldEnable(channel.getStatus(), testSucceeded)) {
            return false;
        }
        if (usingKey != null && !usingKey.isBlank()
                && !channelKeyRuntimeService.enableSelectedKeyWhenChannelAutoDisabled(channel, usingKey)) {
            return false;
        }
        return doEnableChannel(channel);
    }

    private boolean doEnableChannel(ChannelEntity channel) {
        Integer channelId = channel.getId();
        // 清除 status_reason，保留 otherInfo 其他字段
        String updatedOtherInfo = clearStatusReason(channel.getOtherInfo());
        boolean changed = channelRepository.updateStatusAndOtherInfo(
                channelId,
                ChannelConstants.STATUS_ENABLED,
                updatedOtherInfo);
        if (!changed) {
            log.warn("Auto enable persisted no rows, channelId={}", channelId);
            return false;
        }
        channel.setStatus(ChannelConstants.STATUS_ENABLED);
        channel.setOtherInfo(updatedOtherInfo);
        try {
            channelAbilityService.rebuildChannelAbilities(channel);
        } catch (RuntimeException exception) {
            log.warn("Rebuild ability status failed after auto enable, channelId={}, reason={}",
                    channelId, exception.getMessage());
        }
        try {
            channelCacheRefreshService.refresh();
        } catch (RuntimeException exception) {
            log.warn("Channel cache refresh failed after auto enable, channelId={}, reason={}",
                    channelId, exception.getMessage());
        }
        log.info("Channel auto enabled, channelId={}, channelName={}", channelId, channel.getName());
        notifyRootEnabled(channel);
        return true;
    }

    private boolean isAutomaticEnableEnabled() {
        return optionService.getValue("AutomaticEnableChannelEnabled")
                .map(Boolean::parseBoolean)
                .orElse(Boolean.FALSE);
    }

    /**
     * 保留 otherInfo 中除 status_reason 外的其他字段（例如 status_time / balance 相关）
     * Go 端 EnableChannel 传入 reason="" 覆盖 status_reason，语义上等价
     */
    private String clearStatusReason(String currentOtherInfo) {
        Map<String, Object> otherInfo = readOtherInfo(currentOtherInfo);
        if (otherInfo.isEmpty() && (currentOtherInfo == null || currentOtherInfo.isBlank())) {
            return currentOtherInfo;
        }
        otherInfo.put(OTHER_INFO_STATUS_REASON, "");
        try {
            return objectMapper.writeValueAsString(otherInfo);
        } catch (Exception exception) {
            log.warn("Serialize otherInfo failed on auto enable, keep original, reason={}", exception.getMessage());
            return currentOtherInfo;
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
            log.warn("Parse otherInfo failed on auto enable, reset to empty map, reason={}", exception.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private void notifyRootEnabled(ChannelEntity channel) {
        String subject = "Channel #" + channel.getId() + " auto enabled";
        String content = "Channel auto enabled"
                + ", channelId=" + channel.getId()
                + ", channelName=" + channel.getName();
        rootNotifier.notifyRoot(ChannelNotificationType.forStatus(
                channel.getId(), ChannelConstants.STATUS_ENABLED), subject, content);
    }
}
