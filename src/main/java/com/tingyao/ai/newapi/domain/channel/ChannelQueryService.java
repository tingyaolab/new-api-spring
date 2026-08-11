package com.tingyao.ai.newapi.domain.channel;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.web.dto.channel.ChannelView;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ChannelQueryService {

    private static final long OPENAI_MODEL_CREATED = 1_626_777_600L;

    private final ChannelRepository channelRepository;
    private final AbilityRepository abilityRepository;
    private final ObjectMapper objectMapper;

    public ChannelQueryService(ChannelRepository channelRepository,
                               AbilityRepository abilityRepository,
                               ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.abilityRepository = abilityRepository;
        this.objectMapper = objectMapper;
    }

    public MetadataPageResult<ChannelView> listChannels(ChannelSearchCriteria criteria, int page, int pageSize) {
        ensurePersistenceAvailable();
        int safePage = Math.max(page, 1);
        int safePageSize = Math.max(pageSize, 1);
        long total = channelRepository.countChannels(criteria);
        List<ChannelView> items = channelRepository.searchChannels(criteria, safePage, safePageSize).stream()
                .map(this::toView)
                .toList();
        return new MetadataPageResult<>(items, total, safePage, safePageSize);
    }

    public ChannelView getChannel(Integer id) {
        ensurePersistenceAvailable();
        return toView(channelRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found")));
    }

    public Map<Integer, Long> getTypeCounts() {
        return channelRepository.countByType();
    }

    public List<OpenAiModelView> listKnownModels() {
        ensurePersistenceAvailable();
        return abilityRepository.listDistinctEnabledModels().stream()
                .map(modelName -> new OpenAiModelView(modelName, "model", OPENAI_MODEL_CREATED, "openai", null))
                .toList();
    }

    public List<String> listEnabledModels() {
        ensurePersistenceAvailable();
        return abilityRepository.listDistinctEnabledModels();
    }

    public String getTagModels(String tag) {
        ensurePersistenceAvailable();
        if (tag == null || tag.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel tag is required");
        }
        String longestModels = "";
        int modelCount = 0;
        List<ChannelEntity> channels = channelRepository.listByTag(tag.trim());
        for (ChannelEntity channel : channels) {
            String models = channel.getModels();
            if (models == null || models.isBlank()) {
                continue;
            }
            int currentCount = models.split(",").length;
            if (currentCount > modelCount) {
                longestModels = models;
                modelCount = currentCount;
            }
        }
        return longestModels;
    }

    public ChannelView toView(ChannelEntity channelEntity) {
        return new ChannelView(
                channelEntity.getId(),
                channelEntity.getType(),
                channelEntity.getName(),
                channelEntity.getStatus(),
                channelEntity.getWeight(),
                channelEntity.getPriority(),
                channelEntity.getBaseUrl(),
                channelEntity.getModels(),
                channelEntity.getChannelGroup(),
                channelEntity.getUsedQuota(),
                channelEntity.getBalance(),
                channelEntity.getBalanceUpdatedTime(),
                channelEntity.getResponseTime(),
                channelEntity.getTestTime(),
                channelEntity.getCreatedTime(),
                channelEntity.getTag(),
                channelEntity.getModelMapping(),
                channelEntity.getStatusCodeMapping(),
                channelEntity.getAutoBan(),
                channelEntity.getOtherInfo(),
                channelEntity.getRemark(),
                channelEntity.getSetting(),
                channelEntity.getParamOverride(),
                channelEntity.getHeaderOverride(),
                channelEntity.getSettings(),
                channelEntity.getOpenaiOrganization(),
                channelEntity.getTestModel(),
                sanitizeChannelInfo(channelEntity.getChannelInfo()),
                channelEntity.getOther()
        );
    }

    public ChannelSearchCriteria buildCriteria(String keyword,
                                               String model,
                                               String group,
                                               String status,
                                               Integer type,
                                               boolean idSort,
                                               String sortBy,
                                               String sortOrder) {
        return new ChannelSearchCriteria(
                keyword,
                model,
                group,
                parseStatus(status),
                type,
                idSort,
                sortBy,
                sortOrder
        );
    }

    private Integer parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        String normalizedStatus = status.trim();
        if ("enabled".equalsIgnoreCase(normalizedStatus) || "1".equals(normalizedStatus)) {
            return ChannelConstants.STATUS_ENABLED;
        }
        if ("disabled".equalsIgnoreCase(normalizedStatus) || "0".equals(normalizedStatus) || "2".equals(normalizedStatus)) {
            return ChannelConstants.STATUS_MANUAL_DISABLED;
        }
        throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid channel status filter");
    }

    private Map<String, Object> sanitizeChannelInfo(String channelInfo) {
        if (channelInfo == null || channelInfo.isBlank()) {
            return defaultChannelInfo();
        }
        try {
            Map<String, Object> parsedInfo = objectMapper.readValue(channelInfo, new TypeReference<>() {
            });
            parsedInfo.remove("multi_key_disabled_reason");
            parsedInfo.remove("multi_key_disabled_time");
            return parsedInfo;
        } catch (Exception exception) {
            return defaultChannelInfo();
        }
    }

    private Map<String, Object> defaultChannelInfo() {
        Map<String, Object> channelInfo = new LinkedHashMap<>();
        channelInfo.put("is_multi_key", false);
        channelInfo.put("multi_key_size", 0);
        channelInfo.put("multi_key_status_list", null);
        channelInfo.put("multi_key_polling_index", 0);
        channelInfo.put("multi_key_mode", "random");
        return channelInfo;
    }

    private void ensurePersistenceAvailable() {
        if (!channelRepository.isPersistenceAvailable() || !abilityRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel persistence is not available");
        }
    }
}
