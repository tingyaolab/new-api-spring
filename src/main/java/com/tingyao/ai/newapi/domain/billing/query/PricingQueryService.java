package com.tingyao.ai.newapi.domain.billing.query;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.model.PricingRatioSnapshot;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ModelListMetadataService;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ChannelModelMetadataResolver;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupResolver;
import com.tingyao.ai.newapi.domain.relay.route.UserUsableGroupResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.VendorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.web.dto.billing.EndpointInfoView;
import com.tingyao.ai.newapi.web.dto.billing.PricingModelView;
import com.tingyao.ai.newapi.web.dto.billing.PricingResponse;
import com.tingyao.ai.newapi.web.dto.billing.PricingVendorView;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 构建定价目录并按当前用户可用分组裁剪。 */
@Service
public class PricingQueryService {

    private static final String ITEM_PRICING_VERSION =
            "5a90f2b86c08bd983a9a2e6d66c255f4eaef9c4bc934386d2b6ae84ef0ff1f1f";
    private static final String RESPONSE_PRICING_VERSION = "a42d372ccf0b5dd13ecf71203521f9d2";
    private static final Map<String, EndpointInfoView> DEFAULT_ENDPOINTS = buildDefaultEndpoints();

    private final AbilityRepository abilityRepository;
    private final ChannelRepository channelRepository;
    private final VendorRepository vendorRepository;
    private final ModelListMetadataService modelListMetadataService;
    private final ChannelModelMetadataResolver channelModelMetadataResolver;
    private final BillingRatioService billingRatioService;
    private final UserUsableGroupResolver userUsableGroupResolver;
    private final AutoGroupResolver autoGroupResolver;
    private final ObjectMapper objectMapper;

    public PricingQueryService(AbilityRepository abilityRepository,
                               ChannelRepository channelRepository,
                               VendorRepository vendorRepository,
                               ModelListMetadataService modelListMetadataService,
                               ChannelModelMetadataResolver channelModelMetadataResolver,
                               BillingRatioService billingRatioService,
                               UserUsableGroupResolver userUsableGroupResolver,
                               AutoGroupResolver autoGroupResolver,
                               ObjectMapper objectMapper) {
        this.abilityRepository = abilityRepository;
        this.channelRepository = channelRepository;
        this.vendorRepository = vendorRepository;
        this.modelListMetadataService = modelListMetadataService;
        this.channelModelMetadataResolver = channelModelMetadataResolver;
        this.billingRatioService = billingRatioService;
        this.userUsableGroupResolver = userUsableGroupResolver;
        this.autoGroupResolver = autoGroupResolver;
        this.objectMapper = objectMapper;
    }

    public PricingResponse getPricing(String userGroup) {
        Map<String, String> usableGroups = userUsableGroupResolver.resolve(userGroup);
        List<AbilityEntity> abilities = loadEnabledChannelAbilities();
        Map<String, LinkedHashSet<String>> groupsByModel = groupAbilities(abilities);
        List<String> modelNames = new ArrayList<>(groupsByModel.keySet());
        Map<String, ModelEntity> metadataByModel = modelListMetadataService.resolveModelEntityMap(modelNames);
        Map<String, List<String>> endpointTypes = resolveEndpointTypes(abilities, metadataByModel);

        List<PricingModelView> pricingModels = buildPricingModels(
                groupsByModel, metadataByModel, endpointTypes, usableGroups.keySet());
        if (!pricingModels.isEmpty()) {
            pricingModels.get(0).setPricingVersion(ITEM_PRICING_VERSION);
        }

        Map<String, BigDecimal> groupRatios = billingRatioService.resolveGroupRatios(userGroup);
        groupRatios.keySet().removeIf(group -> !usableGroups.containsKey(group));
        return new PricingResponse(
                pricingModels,
                buildVendors(),
                groupRatios,
                usableGroups,
                buildSupportedEndpoint(endpointTypes, metadataByModel),
                autoGroupResolver.resolveForUser(userGroup),
                RESPONSE_PRICING_VERSION
        );
    }

    private List<AbilityEntity> loadEnabledChannelAbilities() {
        List<AbilityEntity> abilities = abilityRepository.listEnabled();
        Set<Integer> channelIds = new LinkedHashSet<>();
        for (AbilityEntity ability : abilities) {
            if (ability.getChannelId() != null) {
                channelIds.add(ability.getChannelId());
            }
        }
        Map<Integer, ChannelEntity> channels = channelRepository.mapEnabledChannelsByIds(channelIds);
        List<AbilityEntity> result = new ArrayList<>();
        for (AbilityEntity ability : abilities) {
            ChannelEntity channel = channels.get(ability.getChannelId());
            if (channel != null && Integer.valueOf(ChannelConstants.STATUS_ENABLED).equals(channel.getStatus())) {
                result.add(ability);
            }
        }
        return result;
    }

    private Map<String, LinkedHashSet<String>> groupAbilities(List<AbilityEntity> abilities) {
        Map<String, LinkedHashSet<String>> groupsByModel = new LinkedHashMap<>();
        for (AbilityEntity ability : abilities) {
            if (ability.getModel() == null || ability.getModel().isBlank()
                    || ability.getAbilityGroup() == null || ability.getAbilityGroup().isBlank()) {
                continue;
            }
            groupsByModel.computeIfAbsent(ability.getModel(), ignored -> new LinkedHashSet<>())
                    .add(ability.getAbilityGroup());
        }
        return groupsByModel;
    }

    private Map<String, List<String>> resolveEndpointTypes(List<AbilityEntity> abilities,
                                                           Map<String, ModelEntity> metadataByModel) {
        Set<Integer> channelIds = new LinkedHashSet<>();
        for (AbilityEntity ability : abilities) {
            channelIds.add(ability.getChannelId());
        }
        Map<Integer, ChannelEntity> channels = channelRepository.mapEnabledChannelsByIds(channelIds);
        Map<String, LinkedHashSet<String>> endpoints = new LinkedHashMap<>();
        for (AbilityEntity ability : abilities) {
            ChannelEntity channel = channels.get(ability.getChannelId());
            if (channel != null) {
                endpoints.computeIfAbsent(ability.getModel(), ignored -> new LinkedHashSet<>())
                        .addAll(channelModelMetadataResolver.resolveEndpointTypes(channel, ability.getModel()));
            }
        }
        for (Map.Entry<String, ModelEntity> entry : metadataByModel.entrySet()) {
            for (String endpointType : parseCustomEndpointTypes(entry.getValue().getEndpoints())) {
                endpoints.computeIfAbsent(entry.getKey(), ignored -> new LinkedHashSet<>()).add(endpointType);
            }
        }
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, LinkedHashSet<String>> entry : endpoints.entrySet()) {
            result.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        return result;
    }

    private List<String> parseCustomEndpointTypes(String json) {
        List<String> result = new ArrayList<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (!root.isObject()) {
                return result;
            }
            root.fields().forEachRemaining(entry -> {
                if (entry.getValue().isTextual() || entry.getValue().isObject()) {
                    result.add(entry.getKey());
                }
            });
        } catch (Exception ignored) {
            // Go 忽略无效的模型端点 JSON。
        }
        return result;
    }

    private List<PricingModelView> buildPricingModels(Map<String, LinkedHashSet<String>> groupsByModel,
                                                      Map<String, ModelEntity> metadataByModel,
                                                      Map<String, List<String>> endpointTypes,
                                                      Set<String> usableGroups) {
        List<PricingModelView> result = new ArrayList<>();
        for (Map.Entry<String, LinkedHashSet<String>> entry : groupsByModel.entrySet()) {
            if (!isVisibleForGroups(entry.getValue(), usableGroups)) {
                continue;
            }
            String modelName = entry.getKey();
            ModelEntity metadata = metadataByModel.get(modelName);
            // 匹配到停用元数据时，Go 不再公开该模型。
            if (metadata != null && !Integer.valueOf(1).equals(metadata.getStatus())) {
                continue;
            }
            PricingRatioSnapshot ratio = billingRatioService.resolvePricingRatio(modelName);
            result.add(new PricingModelView(
                    modelName,
                    metadata == null ? null : metadata.getDescription(),
                    metadata == null ? null : metadata.getIcon(),
                    metadata == null ? null : metadata.getTags(),
                    metadata == null || metadata.getVendorId() == null ? 0 : metadata.getVendorId(),
                    ratio.getQuotaType(), ratio.getModelRatio(), ratio.getModelPrice(), ratio.getCompletionRatio(),
                    ratio.getCacheRatio(), ratio.getCreateCacheRatio(), ratio.getImageRatio(),
                    ratio.getAudioRatio(), ratio.getAudioCompletionRatio(),
                    new ArrayList<>(entry.getValue()), endpointTypes.getOrDefault(modelName, List.of()),
                    ratio.getBillingMode(), ratio.getBillingExpr()
            ));
        }
        return result;
    }

    private boolean isVisibleForGroups(Set<String> enabledGroups, Set<String> usableGroups) {
        if (enabledGroups.contains("all")) {
            return true;
        }
        for (String group : enabledGroups) {
            if (usableGroups.contains(group)) {
                return true;
            }
        }
        return false;
    }

    private List<PricingVendorView> buildVendors() {
        List<PricingVendorView> result = new ArrayList<>();
        for (VendorEntity vendor : vendorRepository.listMetadata()) {
            if (vendor.getId() != null && vendor.getName() != null) {
                result.add(new PricingVendorView(vendor.getId(), vendor.getName(), vendor.getDescription(), vendor.getIcon()));
            }
        }
        return result;
    }

    private Map<String, EndpointInfoView> buildSupportedEndpoint(Map<String, List<String>> endpointsByModel,
                                                                 Map<String, ModelEntity> metadataByModel) {
        Map<String, EndpointInfoView> result = new LinkedHashMap<>();
        for (List<String> endpointTypes : endpointsByModel.values()) {
            for (String endpointType : endpointTypes) {
                EndpointInfoView endpoint = DEFAULT_ENDPOINTS.get(endpointType);
                if (endpoint != null) {
                    result.putIfAbsent(endpointType, endpoint);
                }
            }
        }
        // models.endpoints 的有效配置覆盖内置端点。
        for (ModelEntity metadata : metadataByModel.values()) {
            applyCustomEndpoints(result, metadata.getEndpoints());
        }
        return result;
    }

    private void applyCustomEndpoints(Map<String, EndpointInfoView> endpoints, String json) {
        if (json == null || json.isBlank()) {
            return;
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            if (!root.isObject()) {
                return;
            }
            root.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (value.isTextual()) {
                    endpoints.put(entry.getKey(), new EndpointInfoView(value.asText(), "POST"));
                } else if (value.isObject()) {
                    String path = value.path("path").asText("");
                    String method = value.path("method").asText("POST").toUpperCase();
                    endpoints.put(entry.getKey(), new EndpointInfoView(path, method));
                }
            });
        } catch (Exception ignored) {
            // Go 忽略无效的模型端点 JSON。
        }
    }

    private static Map<String, EndpointInfoView> buildDefaultEndpoints() {
        Map<String, EndpointInfoView> endpoints = new LinkedHashMap<>();
        endpoints.put("openai", new EndpointInfoView("/v1/chat/completions", "POST"));
        endpoints.put("openai-response", new EndpointInfoView("/v1/responses", "POST"));
        endpoints.put("openai-response-compact", new EndpointInfoView("/v1/responses/compact", "POST"));
        endpoints.put("anthropic", new EndpointInfoView("/v1/messages", "POST"));
        endpoints.put("gemini", new EndpointInfoView("/v1beta/models/{model}:generateContent", "POST"));
        endpoints.put("jina-rerank", new EndpointInfoView("/v1/rerank", "POST"));
        endpoints.put("image-generation", new EndpointInfoView("/v1/images/generations", "POST"));
        endpoints.put("embeddings", new EndpointInfoView("/v1/embeddings", "POST"));
        return Map.copyOf(endpoints);
    }
}
