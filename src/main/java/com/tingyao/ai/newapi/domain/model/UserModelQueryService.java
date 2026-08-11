package com.tingyao.ai.newapi.domain.model;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Service
public class UserModelQueryService {

    private static final String DEFAULT_GROUP = "default";

    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;
    private final OptionService optionService;
    private final ObjectMapper objectMapper;

    public UserModelQueryService(AbilityRepository abilityRepository,
                                 ChannelRepository channelRepository,
                                 OptionService optionService,
                                 ObjectMapper objectMapper) {
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
        this.optionService = optionService;
        this.objectMapper = objectMapper;
    }

    public List<String> listUserModels(AuthContext authContext, String requestedGroup) {
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        ensurePersistenceAvailable();

        Set<String> usableGroups = resolveUsableGroups(authContext.getUserGroup());
        String normalizedRequestedGroup = normalizeText(requestedGroup);
        if (normalizedRequestedGroup != null) {
            if (!usableGroups.contains(normalizedRequestedGroup)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Requested group is not available for current user");
            }
            return listEnabledModelsByGroup(normalizedRequestedGroup);
        }

        Set<String> models = new LinkedHashSet<>();
        for (String usableGroup : usableGroups) {
            models.addAll(listEnabledModelsByGroup(usableGroup));
        }
        return models.stream().sorted().toList();
    }

    /** 解析 Playground 请求实际使用的分组，并校验用户可用范围。 */
    public String resolvePlaygroundGroup(String userGroup, String requestedGroup) {
        Set<String> usableGroups = resolveUsableGroups(userGroup);
        String normalizedRequestedGroup = normalizeText(requestedGroup);
        if (normalizedRequestedGroup != null) {
            if (!usableGroups.contains(normalizedRequestedGroup)) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "Requested group is not available for current user");
            }
            return normalizedRequestedGroup;
        }

        String normalizedUserGroup = normalizeText(userGroup);
        return normalizedUserGroup == null ? DEFAULT_GROUP : normalizedUserGroup;
    }

    public Map<String, Map<String, Object>> listUserGroups(AuthContext authContext) {
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return buildUserGroups(authContext.getUserGroup());
    }

    /** 公开入口按匿名用户语义返回系统可用分组。 */
    public Map<String, Map<String, Object>> listPublicUserGroups() {
        return buildUserGroups(null);
    }

    private Map<String, Map<String, Object>> buildUserGroups(String userGroup) {
        Map<String, String> usableGroups = resolveUsableGroupDescriptions(userGroup);
        Map<String, BigDecimal> groupRatios = loadGroupRatios();
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();

        for (Map.Entry<String, BigDecimal> entry : groupRatios.entrySet()) {
            String groupName = entry.getKey();
            if (!usableGroups.containsKey(groupName)) {
                continue;
            }
            Map<String, Object> groupView = new LinkedHashMap<>();
            groupView.put("ratio", entry.getValue());
            groupView.put("desc", usableGroups.get(groupName));
            result.put(groupName, groupView);
        }

        if (usableGroups.containsKey("auto")) {
            Map<String, Object> autoGroupView = new LinkedHashMap<>();
            autoGroupView.put("ratio", "自动");
            autoGroupView.put("desc", usableGroups.get("auto"));
            result.put("auto", autoGroupView);
        }
        return result;
    }

    public Map<Integer, List<String>> listDashboardModels() {
        ensurePersistenceAvailable();
        Map<Integer, Set<String>> modelsByChannel = new LinkedHashMap<>();
        Set<Integer> channelIds = new LinkedHashSet<>();
        List<AbilityEntity> abilities = abilityRepository.listEnabled();
        for (AbilityEntity ability : abilities) {
            if (ability.getChannelId() == null || ability.getModel() == null || ability.getModel().isBlank()) {
                continue;
            }
            channelIds.add(ability.getChannelId());
        }

        Set<Integer> enabledChannelIds = channelRepository.listEnabledChannelIds(channelIds);
        for (AbilityEntity ability : abilities) {
            if (ability.getChannelId() == null
                    || !enabledChannelIds.contains(ability.getChannelId())
                    || ability.getModel() == null
                    || ability.getModel().isBlank()) {
                continue;
            }
            modelsByChannel.computeIfAbsent(ability.getChannelId(), ignored -> new TreeSet<>())
                    .add(ability.getModel());
        }
        Map<Integer, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<Integer, Set<String>> entry : modelsByChannel.entrySet()) {
            result.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return result;
    }

    private List<String> listEnabledModelsByGroup(String group) {
        List<AbilityEntity> abilities = abilityRepository.listEnabledByGroup(group);
        Set<Integer> channelIds = new LinkedHashSet<>();
        for (AbilityEntity ability : abilities) {
            if (ability.getChannelId() != null) {
                channelIds.add(ability.getChannelId());
            }
        }
        Set<Integer> enabledChannelIds = channelRepository.listEnabledChannelIds(channelIds);
        Set<String> models = new TreeSet<>();
        for (AbilityEntity ability : abilities) {
            if (!enabledChannelIds.contains(ability.getChannelId())) {
                continue;
            }
            String model = ability.getModel();
            if (model != null && !model.isBlank()) {
                models.add(model);
            }
        }
        return List.copyOf(models);
    }

    private Set<String> resolveUsableGroups(String userGroup) {
        Map<String, String> configuredGroups = resolveUsableGroupDescriptions(userGroup);
        Set<String> groups = new LinkedHashSet<>(configuredGroups.keySet());
        if (groups.isEmpty()) {
            groups.add(DEFAULT_GROUP);
        }
        return groups;
    }

    private Map<String, String> resolveUsableGroupDescriptions(String userGroup) {
        Map<String, String> configuredGroups = loadConfiguredUsableGroups();
        if (configuredGroups.isEmpty()) {
            configuredGroups.put("default", "默认分组");
            configuredGroups.put("vip", "vip分组");
        }
        String normalizedUserGroup = normalizeText(userGroup);
        if (normalizedUserGroup != null && !configuredGroups.containsKey(normalizedUserGroup)) {
            configuredGroups.put(normalizedUserGroup, "用户分组");
        }
        return configuredGroups;
    }

    private Map<String, String> loadConfiguredUsableGroups() {
        return optionService.getValue("UserUsableGroups")
                .map(this::parseUsableGroups)
                .orElseGet(LinkedHashMap::new);
    }

    private Map<String, String> parseUsableGroups(String value) {
        if (value == null || value.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<LinkedHashMap<String, String>>() {
            });
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid UserUsableGroups option");
        }
    }

    private Map<String, BigDecimal> loadGroupRatios() {
        return optionService.getValue("GroupRatio")
                .map(this::parseGroupRatios)
                .orElseGet(this::buildDefaultGroupRatios);
    }

    private Map<String, BigDecimal> parseGroupRatios(String value) {
        if (value == null || value.isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            return objectMapper.readValue(value, new TypeReference<LinkedHashMap<String, BigDecimal>>() {
            });
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Invalid GroupRatio option");
        }
    }

    private Map<String, BigDecimal> buildDefaultGroupRatios() {
        Map<String, BigDecimal> ratios = new LinkedHashMap<>();
        ratios.put(DEFAULT_GROUP, BigDecimal.ONE);
        ratios.put("vip", BigDecimal.ONE);
        ratios.put("svip", BigDecimal.ONE);
        return ratios;
    }

    private String normalizeText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }

    private void ensurePersistenceAvailable() {
        if (!abilityRepository.isPersistenceAvailable() || !channelRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User model persistence is not available");
        }
    }
}
