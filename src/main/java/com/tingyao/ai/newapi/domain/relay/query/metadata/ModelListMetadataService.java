package com.tingyao.ai.newapi.domain.relay.query.metadata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** 组装模型列表的 owner、默认字段与端点元数据。 */
@Service
public class ModelListMetadataService {

    private static final long OPENAI_MODEL_CREATED = 1_626_777_600L;
    private static final String OPENAI_MODEL_OBJECT = "model";
    private static final String CUSTOM_MODEL_OWNER = "custom";
    private static final int NAME_RULE_EXACT = 0;
    private static final int NAME_RULE_PREFIX = 1;
    private static final int NAME_RULE_CONTAINS = 2;
    private static final int NAME_RULE_SUFFIX = 3;

    /** 首选 owner 顺序严格复现 Go 查询排序。 */
    private static final Comparator<AbilityEntity> PREFERRED_OWNER_ORDER = Comparator
            .comparingLong((AbilityEntity ability) -> defaultLong(ability.getPriority())).reversed()
            .thenComparing(Comparator.comparingInt((AbilityEntity ability) -> defaultInt(ability.getWeight())).reversed())
            .thenComparingInt(ability -> defaultInt(ability.getChannelId()));

    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;
    private final ModelRepository modelRepository;
    private final ChannelModelMetadataResolver channelModelMetadataResolver;
    private final ObjectMapper objectMapper;

    public ModelListMetadataService(AbilityRepository abilityRepository,
                                    ChannelRepository channelRepository,
                                    ModelRepository modelRepository,
                                    ChannelModelMetadataResolver channelModelMetadataResolver,
                                    ObjectMapper objectMapper) {
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
        this.modelRepository = modelRepository;
        this.channelModelMetadataResolver = channelModelMetadataResolver;
        this.objectMapper = objectMapper;
    }

    /** 为已完成可见性过滤的模型生成 OpenAI 元数据。 */
    public List<OpenAiModelView> buildModelViews(List<String> modelNames,
                                                 List<String> ownerGroups) {
        List<AbilityEntity> enabledAbilities = abilityRepository.listEnabled();
        Map<Integer, ChannelEntity> channelEntityMap = loadChannelEntityMap(enabledAbilities);
        Map<String, String> ownerByModel = resolvePreferredOwners(modelNames, ownerGroups, enabledAbilities, channelEntityMap);
        Map<String, ModelEntity> modelEntityMap = resolveModelEntityMap(modelNames);
        Map<String, List<String>> endpointTypesByModel = resolveEndpointTypes(enabledAbilities, channelEntityMap, modelEntityMap);

        List<OpenAiModelView> modelViews = new ArrayList<>(modelNames.size());
        for (String modelName : modelNames) {
            String owner = ownerByModel.getOrDefault(modelName, CUSTOM_MODEL_OWNER);
            List<String> endpointTypes = endpointTypesByModel.getOrDefault(modelName, List.of());
            modelViews.add(new OpenAiModelView(
                    modelName,
                    OPENAI_MODEL_OBJECT,
                    OPENAI_MODEL_CREATED,
                    owner,
                    endpointTypes
            ));
        }
        return modelViews;
    }

    /** 复用 Go exact、prefix、suffix、contains 顺序匹配模型元数据。 */
    public Map<String, ModelEntity> resolveModelEntityMap(List<String> modelNames) {
        Set<String> normalizedModelNames = normalizeValues(modelNames);
        List<ModelEntity> modelEntities = modelRepository.listMetadata();
        Map<String, ModelEntity> modelEntityMap = new LinkedHashMap<>();

        // 精确规则必须优先于后续模糊规则。
        applyMetadataRule(normalizedModelNames, modelEntities, modelEntityMap, NAME_RULE_EXACT);
        applyMetadataRule(normalizedModelNames, modelEntities, modelEntityMap, NAME_RULE_PREFIX);
        applyMetadataRule(normalizedModelNames, modelEntities, modelEntityMap, NAME_RULE_SUFFIX);
        applyMetadataRule(normalizedModelNames, modelEntities, modelEntityMap, NAME_RULE_CONTAINS);
        return modelEntityMap;
    }

    private void applyMetadataRule(Set<String> modelNames,
                                   List<ModelEntity> modelEntities,
                                   Map<String, ModelEntity> modelEntityMap,
                                   int expectedRule) {
        for (ModelEntity modelEntity : modelEntities) {
            if (defaultInt(modelEntity.getNameRule()) != expectedRule
                    || modelEntity.getModelName() == null
                    || modelEntity.getModelName().isEmpty()) {
                continue;
            }
            for (String modelName : modelNames) {
                if (!modelEntityMap.containsKey(modelName)
                        && matchesMetadataRule(modelName, modelEntity.getModelName(), expectedRule)) {
                    modelEntityMap.put(modelName, modelEntity);
                }
            }
        }
    }

    private boolean matchesMetadataRule(String modelName, String metadataName, int rule) {
        return switch (rule) {
            case NAME_RULE_PREFIX -> modelName.startsWith(metadataName);
            case NAME_RULE_CONTAINS -> modelName.contains(metadataName);
            case NAME_RULE_SUFFIX -> modelName.endsWith(metadataName);
            default -> modelName.equals(metadataName);
        };
    }

    private Map<Integer, ChannelEntity> loadChannelEntityMap(List<AbilityEntity> enabledAbilities) {
        // 端点缓存需要读取全部关联渠道，包含当前已停用渠道。
        Set<Integer> channelIds = new LinkedHashSet<>();
        for (AbilityEntity ability : enabledAbilities) {
            if (ability.getChannelId() != null) {
                channelIds.add(ability.getChannelId());
            }
        }
        return channelRepository.listByIds(channelIds).stream()
                .filter(channel -> channel.getId() != null)
                .collect(LinkedHashMap::new,
                        (result, channel) -> result.putIfAbsent(channel.getId(), channel),
                        LinkedHashMap::putAll);
    }

    private Map<String, String> resolvePreferredOwners(List<String> modelNames,
                                                       List<String> ownerGroups,
                                                       List<AbilityEntity> enabledAbilities,
                                                       Map<Integer, ChannelEntity> channelEntityMap) {
        Set<String> visibleModels = normalizeValues(modelNames);
        Set<String> normalizedGroups = normalizeValues(ownerGroups);
        Map<String, String> ownerByModel = new LinkedHashMap<>();
        if (normalizedGroups.isEmpty()) {
            return ownerByModel;
        }

        // owner 只允许来自当前分组中的启用渠道。
        List<AbilityEntity> ownerCandidates = new ArrayList<>();
        for (AbilityEntity ability : enabledAbilities) {
            if (visibleModels.contains(ability.getModel())
                    && normalizedGroups.contains(ability.getAbilityGroup())
                    && isEnabledChannel(channelEntityMap.get(ability.getChannelId()))) {
                ownerCandidates.add(ability);
            }
        }
        ownerCandidates.sort(PREFERRED_OWNER_ORDER);
        for (AbilityEntity ability : ownerCandidates) {
            // 排序后的首个能力即该模型的首选渠道。
            if (ownerByModel.containsKey(ability.getModel())) {
                continue;
            }
            ChannelEntity channelEntity = channelEntityMap.get(ability.getChannelId());
            ownerByModel.put(ability.getModel(), channelModelMetadataResolver.resolveOwnerName(channelEntity.getType()));
        }
        return ownerByModel;
    }

    private Map<String, List<String>> resolveEndpointTypes(List<AbilityEntity> enabledAbilities,
                                                           Map<Integer, ChannelEntity> channelEntityMap,
                                                           Map<String, ModelEntity> modelEntityMap) {
        Map<String, LinkedHashSet<String>> endpointTypesByModel = new LinkedHashMap<>();
        for (AbilityEntity ability : enabledAbilities) {
            // Go 定价缓存按全部启用能力合并端点，不按用户分组裁剪。
            if (ability.getModel() == null || ability.getModel().isBlank()) {
                continue;
            }
            ChannelEntity channelEntity = channelEntityMap.get(ability.getChannelId());
            if (channelEntity == null) {
                continue;
            }
            endpointTypesByModel.computeIfAbsent(ability.getModel(), ignored -> new LinkedHashSet<>())
                    .addAll(channelModelMetadataResolver.resolveEndpointTypes(channelEntity, ability.getModel()));
        }

        // 模型自定义端点在渠道推断结果之后追加，保持 Go 的端点优先级。
        for (Map.Entry<String, ModelEntity> entry : modelEntityMap.entrySet()) {
            List<String> customEndpointTypes = parseCustomEndpointTypes(entry.getValue().getEndpoints());
            if (!customEndpointTypes.isEmpty()) {
                endpointTypesByModel.computeIfAbsent(entry.getKey(), ignored -> new LinkedHashSet<>())
                        .addAll(customEndpointTypes);
            }
        }

        Map<String, List<String>> result = new LinkedHashMap<>();
        endpointTypesByModel.forEach((modelName, endpointTypes) -> result.put(modelName, List.copyOf(endpointTypes)));
        return result;
    }

    private List<String> parseCustomEndpointTypes(String endpoints) {
        if (endpoints == null || endpoints.isBlank()) {
            return List.of();
        }
        try {
            // Go 仅接受字符串或对象值，其他 JSON 值不会形成端点。
            JsonNode rootNode = objectMapper.readTree(endpoints);
            if (!rootNode.isObject()) {
                return List.of();
            }
            List<String> endpointTypes = new ArrayList<>();
            rootNode.fields().forEachRemaining(entry -> {
                if (!entry.getKey().isBlank() && (entry.getValue().isTextual() || entry.getValue().isObject())) {
                    endpointTypes.add(entry.getKey());
                }
            });
            return endpointTypes;
        } catch (Exception exception) {
            return List.of();
        }
    }

    private Set<String> normalizeValues(Collection<String> values) {
        Set<String> normalizedValues = new LinkedHashSet<>();
        if (values == null) {
            return normalizedValues;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                normalizedValues.add(value.trim());
            }
        }
        return normalizedValues;
    }

    private boolean isEnabledChannel(ChannelEntity channelEntity) {
        return channelEntity != null && Objects.equals(channelEntity.getStatus(), ChannelConstants.STATUS_ENABLED);
    }

    private static long defaultLong(Long value) {
        return value == null ? 0L : value;
    }

    private static int defaultInt(Integer value) {
        return value == null ? 0 : value;
    }
}
