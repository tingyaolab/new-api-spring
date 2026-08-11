package com.tingyao.ai.newapi.domain.channel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyCommandSupport;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.web.dto.channel.ChannelCreateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelPayloadRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelUpdateRequest;
import com.tingyao.ai.newapi.web.dto.channel.ChannelView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.beans.BeanUtils;

@Service
public class ChannelCommandService {

    private static final Logger log = LoggerFactory.getLogger(ChannelCommandService.class);

    private final ChannelRepository channelRepository;
    private final AbilityRepository abilityRepository;
    private final ChannelAbilityService channelAbilityService;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final ChannelQueryService channelQueryService;
    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelMultiKeyCommandSupport channelMultiKeyCommandSupport;
    private final ObjectMapper objectMapper;

    public ChannelCommandService(ChannelRepository channelRepository,
                                 AbilityRepository abilityRepository,
                                 ChannelAbilityService channelAbilityService,
                                 ChannelCacheRefreshService channelCacheRefreshService,
                                 ChannelQueryService channelQueryService,
                                 ChannelKeyCodec channelKeyCodec,
                                 ChannelMultiKeyCommandSupport channelMultiKeyCommandSupport,
                                 ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.abilityRepository = abilityRepository;
        this.channelAbilityService = channelAbilityService;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.channelQueryService = channelQueryService;
        this.channelKeyCodec = channelKeyCodec;
        this.channelMultiKeyCommandSupport = channelMultiKeyCommandSupport;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public int createChannels(ChannelCreateRequest request) {
        ensurePersistenceAvailable();
        ChannelPayloadRequest channelRequest = requireChannelPayload(request);
        String mode = normalizeMode(request.getMode());
        List<String> keys = channelMultiKeyCommandSupport.resolveCreationKeys(channelRequest, mode);
        if (!ChannelConstants.DEFAULT_CREATE_MODE.equals(mode)
                && !"batch".equals(mode)
                && !"multi_to_single".equals(mode)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Unsupported channel create mode");
        }
        int multiKeySize = "multi_to_single".equals(mode)
                ? channelMultiKeyCommandSupport.countInputKeys(channelRequest)
                : 0;
        String multiKeyChannelInfo = "multi_to_single".equals(mode)
                ? channelMultiKeyCommandSupport.buildMultiKeyChannelInfo(
                        channelRequest.getChannelInfo(), multiKeySize, request.getMultiKeyMode())
                : null;

        int createdCount = 0;
        long now = Instant.now().getEpochSecond();
        for (String key : keys) {
            ChannelEntity channelEntity = new ChannelEntity();
            String name = buildChannelName(channelRequest.getName(), key, mode, keys.size(), request.getBatchAddSetKeyPrefix2Name());
            fillChannelEntity(channelEntity, channelRequest, key, name, multiKeyChannelInfo);
            channelEntity.setStatus(ChannelConstants.STATUS_ENABLED);
            channelEntity.setCreatedTime(now);
            channelEntity.setUsedQuota(0L);
            channelRepository.insert(channelEntity);
            channelAbilityService.rebuildChannelAbilities(channelEntity);
            createdCount++;
        }
        channelCacheRefreshService.refresh();
        log.info("Channel create completed, count={}", createdCount);
        return createdCount;
    }

    @Transactional
    public ChannelView updateChannel(ChannelUpdateRequest request) {
        ensurePersistenceAvailable();
        Integer channelId = requireChannelId(request.getId());
        ChannelEntity channelEntity = channelRepository.findById(channelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found"));

        String key = normalizeNullableText(request.getKey());
        Map<String, Object> channelInfo = channelMultiKeyCommandSupport.readChannelInfo(channelEntity.getChannelInfo());
        channelMultiKeyCommandSupport.applyRequestedMultiKeyMode(channelInfo, request.getMultiKeyMode());
        if (channelMultiKeyCommandSupport.isMultiKey(channelInfo)
                && "append".equals(normalizeNullableText(request.getKeyMode())) && key != null) {
            key = channelMultiKeyCommandSupport.appendMultiKeys(channelEntity, request, key);
        }
        if (channelMultiKeyCommandSupport.isMultiKey(channelInfo) && key != null) {
            ChannelPayloadRequest effectiveRequest = new ChannelPayloadRequest();
            effectiveRequest.setType(request.getType() == null ? channelEntity.getType() : request.getType());
            effectiveRequest.setSettings(request.getSettings() == null ? channelEntity.getSettings() : request.getSettings());
            channelInfo.put("multi_key_size", channelMultiKeyCommandSupport.splitKeysForChannel(effectiveRequest, key).size());
        }
        fillChannelEntity(channelEntity, request, key, null, channelMultiKeyCommandSupport.writeChannelInfo(channelInfo));
        channelRepository.update(channelEntity);
        channelAbilityService.rebuildChannelAbilities(channelEntity);
        channelCacheRefreshService.refresh();
        log.info("Channel update completed, channelId={}", channelId);
        return channelQueryService.toView(channelEntity);
    }

    @Transactional
    public boolean updateChannelStatus(Integer channelId, Integer status) {
        ensurePersistenceAvailable();
        Integer normalizedStatus = requireManageableStatus(status);
        Integer normalizedChannelId = requireChannelId(channelId);
        boolean changed = channelRepository.updateStatus(normalizedChannelId, normalizedStatus);
        ChannelEntity channelEntity = channelRepository.findById(normalizedChannelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found"));
        channelAbilityService.rebuildChannelAbilities(channelEntity);
        channelCacheRefreshService.refresh();
        log.info("Channel status update completed, channelId={}, status={}, changed={}", normalizedChannelId, normalizedStatus, changed);
        return changed;
    }

    @Transactional
    public int batchUpdateChannelStatus(List<Integer> ids, Integer status) {
        ensurePersistenceAvailable();
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel ids are required");
        }
        int changedCount = 0;
        for (Integer id : ids) {
            if (updateChannelStatus(id, status)) {
                changedCount++;
            }
        }
        return changedCount;
    }

    @Transactional
    public void deleteChannel(Integer channelId) {
        ensurePersistenceAvailable();
        Integer normalizedChannelId = requireChannelId(channelId);
        channelRepository.findById(normalizedChannelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found"));
        channelAbilityService.deleteChannelAbilities(normalizedChannelId);
        channelRepository.deleteById(normalizedChannelId);
        channelCacheRefreshService.refresh();
        log.info("Channel delete completed, channelId={}", normalizedChannelId);
    }

    @Transactional
    public int batchDeleteChannels(List<Integer> ids) {
        ensurePersistenceAvailable();
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel ids are required");
        }
        channelAbilityService.deleteChannelAbilities(ids);
        channelRepository.deleteByIds(ids);
        channelCacheRefreshService.refresh();
        log.info("Channel batch delete completed, count={}", ids.size());
        return ids.size();
    }

    @Transactional
    public int deleteDisabledChannels() {
        ensurePersistenceAvailable();
        List<Integer> deletedIds = channelRepository.deleteDisabledChannels();
        abilityRepository.deleteByChannelIds(deletedIds);
        channelCacheRefreshService.refresh();
        log.info("Disabled channel delete completed, count={}", deletedIds.size());
        return deletedIds.size();
    }

    @Transactional
    public void updateChannelsStatusByTag(String tag, boolean enabled) {
        ensurePersistenceAvailable();
        String normalizedTag = requireTag(tag);
        int status = enabled ? ChannelConstants.STATUS_ENABLED : ChannelConstants.STATUS_MANUAL_DISABLED;
        channelRepository.updateStatusByTag(normalizedTag, status);
        rebuildChannelAbilities(channelRepository.listByTag(normalizedTag));
        channelCacheRefreshService.refresh();
        log.info("Channel tag status update completed, tag={}, status={}", normalizedTag, status);
    }

    @Transactional
    public int updateChannelsTag(List<Integer> ids, String tag) {
        ensurePersistenceAvailable();
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel ids are required");
        }
        channelRepository.updateTagByIds(ids, normalizeNullableText(tag));
        rebuildChannelAbilities(channelRepository.listByIds(ids));
        channelCacheRefreshService.refresh();
        log.info("Channel batch tag update completed, count={}", ids.size());
        return ids.size();
    }

    @Transactional
    public Integer copyChannel(Integer channelId, String suffix, boolean resetBalance) {
        ensurePersistenceAvailable();
        Integer normalizedChannelId = requireChannelId(channelId);
        ChannelEntity origin = channelRepository.findById(normalizedChannelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found"));

        ChannelEntity clone = new ChannelEntity();
        BeanUtils.copyProperties(origin, clone);
        clone.setId(null);
        clone.setCreatedTime(Instant.now().getEpochSecond());
        clone.setName(origin.getName() + defaultText(suffix, "_复制"));
        clone.setTestTime(0L);
        clone.setResponseTime(0);
        if (resetBalance) {
            clone.setBalance(BigDecimal.ZERO);
            clone.setUsedQuota(0L);
        }
        channelRepository.insert(clone);
        channelAbilityService.rebuildChannelAbilities(clone);
        channelCacheRefreshService.refresh();
        log.info("Channel copy completed, sourceChannelId={}, channelId={}", normalizedChannelId, clone.getId());
        return clone.getId();
    }

    @Transactional
    public ChannelAbilityRepairResult repairAllChannelAbilities() {
        ensurePersistenceAvailable();
        int success = 0;
        int fails = 0;
        for (ChannelEntity channel : channelRepository.listAll()) {
            try {
                channelAbilityService.rebuildChannelAbilities(channel);
                success++;
            } catch (RuntimeException exception) {
                fails++;
                log.warn("Channel ability repair failed, channelId={}", channel.getId(), exception);
            }
        }
        channelCacheRefreshService.refresh();
        log.info("Channel ability repair completed, success={}, fails={}", success, fails);
        return new ChannelAbilityRepairResult(success, fails);
    }

    private void fillChannelEntity(ChannelEntity channelEntity, ChannelPayloadRequest request, String key) {
        fillChannelEntity(channelEntity, request, key, null, null);
    }

    private void fillChannelEntity(ChannelEntity channelEntity,
                                   ChannelPayloadRequest request,
                                   String key,
                                   String name,
                                   String channelInfo) {
        validatePayload(request, key != null);
        channelEntity.setType(defaultType(request.getType()));
        if (key != null) {
            channelKeyCodec.replace(channelEntity, key);
        }
        channelEntity.setOpenaiOrganization(normalizeNullableText(request.getOpenaiOrganization()));
        channelEntity.setTestModel(normalizeNullableText(request.getTestModel()));
        channelEntity.setName(requireName(name == null ? request.getName() : name));
        channelEntity.setWeight(defaultWeight(request.getWeight()));
        channelEntity.setPriority(defaultPriority(request.getPriority()));
        channelEntity.setAutoBan(defaultAutoBan(request.getAutoBan()));
        channelEntity.setBaseUrl(defaultText(request.getBaseUrl(), ""));
        channelEntity.setOther(normalizeNullableText(request.getOther()));
        channelEntity.setModels(normalizeNullableText(request.getModels()));
        channelEntity.setModelMapping(normalizeNullableText(request.getModelMapping()));
        channelEntity.setStatusCodeMapping(defaultText(request.getStatusCodeMapping(), ""));
        channelEntity.setChannelGroup(defaultText(request.getGroup(), ChannelConstants.DEFAULT_GROUP));
        channelEntity.setTag(normalizeNullableText(request.getTag()));
        channelEntity.setSetting(normalizeNullableText(request.getSetting()));
        channelEntity.setParamOverride(normalizeNullableText(request.getParamOverride()));
        channelEntity.setHeaderOverride(normalizeNullableText(request.getHeaderOverride()));
        channelEntity.setSettings(defaultText(request.getSettings(), "{}"));
        channelEntity.setRemark(normalizeNullableText(request.getRemark()));
        channelEntity.setChannelInfo(channelInfo == null
                ? normalizeNullableText(request.getChannelInfo())
                : channelInfo);
        channelEntity.setOtherInfo(normalizeNullableText(request.getOtherInfo()));
    }

    private void validatePayload(ChannelPayloadRequest request, boolean keyProvided) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel cannot be empty");
        }
        if (keyProvided && request.getKey() != null && request.getKey().length() > 16_384) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel key is too long");
        }
        validateModelNames(request.getModels());
        validateJson("model_mapping", request.getModelMapping());
        validateJson("status_code_mapping", request.getStatusCodeMapping());
        validateJson("setting", request.getSetting());
        validateJson("param_override", request.getParamOverride());
        validateJson("header_override", request.getHeaderOverride());
        validateJson("settings", request.getSettings());
        validateJson("channel_info", request.getChannelInfo());
    }

    private void validateModelNames(String models) {
        if (models == null || models.isBlank()) {
            return;
        }
        String[] modelNames = models.split(",");
        for (String modelName : modelNames) {
            String trimmedModelName = modelName.trim();
            if (trimmedModelName.length() > 255) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model name is too long: " + trimmedModelName);
            }
        }
    }

    private void validateJson(String fieldName, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        try {
            objectMapper.readTree(value);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel " + fieldName + " must be valid JSON");
        }
    }

    private ChannelPayloadRequest requireChannelPayload(ChannelCreateRequest request) {
        if (request == null || request.getChannel() == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel cannot be empty");
        }
        return request.getChannel();
    }

    private String buildChannelName(String originalName,
                                    String key,
                                    String mode,
                                    int keyCount,
                                    Boolean appendKeyPrefix) {
        String name = requireName(originalName);
        if (!"batch".equals(mode) || !Boolean.TRUE.equals(appendKeyPrefix) || keyCount <= 1) {
            return name;
        }
        String keyPrefix = key.length() > 8 ? key.substring(0, 8) : key;
        return name + " " + keyPrefix;
    }

    private String normalizeMode(String mode) {
        String normalizedMode = normalizeNullableText(mode);
        return normalizedMode == null ? ChannelConstants.DEFAULT_CREATE_MODE : normalizedMode;
    }

    private Integer requireChannelId(Integer channelId) {
        if (channelId == null || channelId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel id is required");
        }
        return channelId;
    }

    private String requireTag(String tag) {
        String normalizedTag = normalizeNullableText(tag);
        if (normalizedTag == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel tag is required");
        }
        return normalizedTag;
    }

    private void rebuildChannelAbilities(List<ChannelEntity> channels) {
        for (ChannelEntity channel : channels) {
            channelAbilityService.rebuildChannelAbilities(channel);
        }
    }

    private Integer requireManageableStatus(Integer status) {
        if (status == null
                || (status != ChannelConstants.STATUS_ENABLED && status != ChannelConstants.STATUS_MANUAL_DISABLED)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel status must be 1 or 2");
        }
        return status;
    }

    private String requireName(String name) {
        String normalizedName = normalizeNullableText(name);
        if (normalizedName == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel name is required");
        }
        return normalizedName;
    }

    private Integer defaultType(Integer type) {
        return type == null ? 1 : type;
    }

    private Integer defaultWeight(Integer weight) {
        return weight == null ? 0 : weight;
    }

    private Long defaultPriority(Long priority) {
        return priority == null ? 0L : priority;
    }

    private Integer defaultAutoBan(Integer autoBan) {
        return autoBan == null ? 1 : autoBan;
    }

    private String defaultText(String text, String defaultValue) {
        String normalizedText = normalizeNullableText(text);
        return normalizedText == null ? defaultValue : normalizedText;
    }

    private String normalizeNullableText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }

    private void ensurePersistenceAvailable() {
        if (!channelRepository.isPersistenceAvailable() || !abilityRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel persistence is not available");
        }
    }
}
