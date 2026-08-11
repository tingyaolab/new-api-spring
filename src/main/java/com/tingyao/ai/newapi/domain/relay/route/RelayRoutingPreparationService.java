package com.tingyao.ai.newapi.domain.relay.route;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelCache;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityService;
import com.tingyao.ai.newapi.domain.token.access.TokenModelAccessService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 为不同 Relay 协议复用令牌、亲和性和渠道元数据选路规则。 */
@Service
public class RelayRoutingPreparationService {

    private final ChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ChannelAffinityService channelAffinityService;
    private final ChannelCache channelCache;
    private final TokenModelAccessService tokenModelAccessService;

    public RelayRoutingPreparationService(ChannelRepository channelRepository, UserRepository userRepository,
                                          ObjectMapper objectMapper, ChannelAffinityService channelAffinityService,
                                          ChannelCache channelCache,
                                          TokenModelAccessService tokenModelAccessService) {
        this.channelRepository = channelRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.channelAffinityService = channelAffinityService;
        this.channelCache = channelCache;
        this.tokenModelAccessService = tokenModelAccessService;
    }

    public RelayRoutePreparation prepare(TokenContext tokenContext, String requestModel, String requestPath,
                                         JsonNode requestBody, Map<String, String> requestHeaders, int retryIndex,
                                         Integer requestedChannelId) {
        ensurePersistenceAvailable();
        tokenModelAccessService.validateAllowedModel(tokenContext, requestModel);
        String effectiveGroup = resolveEffectiveGroup(tokenContext);
        ChannelAffinityPreselectResult affinityPreselect = tryAffinityPreselect(tokenContext, requestModel,
                requestPath, requestBody, requestHeaders, effectiveGroup, retryIndex, requestedChannelId);
        Integer resolvedChannelId = resolveRequestedChannelId(requestedChannelId, tokenContext, affinityPreselect,
                effectiveGroup, requestModel);
        return new RelayRoutePreparation(effectiveGroup, affinityPreselect, resolvedChannelId);
    }

    public ChannelEntity loadSelectedChannel(ChannelRuntimeSnapshot selectedRoute) {
        if (selectedRoute == null || selectedRoute.getId() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Selected channel id is missing");
        }
        ChannelEntity selectedChannel = channelRepository.mapEnabledChannelsByIds(List.of(selectedRoute.getId()))
                .get(selectedRoute.getId());
        if (selectedChannel == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Selected channel is no longer available");
        }
        return selectedChannel;
    }

    public String resolveUpstreamModel(ChannelRuntimeSnapshot selectedRoute, String requestModel) {
        if (selectedRoute.getModelMapping() == null || selectedRoute.getModelMapping().isBlank()) {
            return requestModel;
        }
        try {
            Map<String, String> modelMapping = objectMapper.readValue(selectedRoute.getModelMapping(),
                    new TypeReference<LinkedHashMap<String, String>>() {
                    });
            String mappedModel = modelMapping.get(requestModel);
            return mappedModel == null || mappedModel.isBlank() ? requestModel : mappedModel.trim();
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel model mapping is invalid");
        }
    }

    public AbilityEntity toAbilityEntity(ChannelRuntimeSnapshot selectedRoute) {
        AbilityEntity abilityEntity = new AbilityEntity();
        abilityEntity.setAbilityGroup(selectedRoute.getGroup());
        abilityEntity.setModel(selectedRoute.getModel());
        abilityEntity.setChannelId(selectedRoute.getId());
        abilityEntity.setEnabled(true);
        abilityEntity.setPriority(selectedRoute.getPriority());
        abilityEntity.setWeight(selectedRoute.getWeight());
        return abilityEntity;
    }

    private ChannelAffinityPreselectResult tryAffinityPreselect(TokenContext tokenContext, String requestModel,
                                                                 String requestPath, JsonNode requestBody,
                                                                 Map<String, String> requestHeaders,
                                                                 String effectiveGroup, int retryIndex,
                                                                 Integer requestedChannelId) {
        if (retryIndex > 0 || requestedChannelId != null || tokenContext.getSpecificChannelId() != null) {
            return ChannelAffinityPreselectResult.empty();
        }
        return channelAffinityService.preselect(requestModel, requestPath, effectiveGroup, requestBody,
                requestHeaders == null ? Map.of() : requestHeaders, buildContextInts(tokenContext),
                buildContextStrings(tokenContext, requestModel, effectiveGroup, requestPath));
    }

    private Integer resolveRequestedChannelId(Integer requestedChannelId, TokenContext tokenContext,
                                              ChannelAffinityPreselectResult affinityPreselect,
                                              String effectiveGroup, String requestModel) {
        if (requestedChannelId != null) {
            return requestedChannelId;
        }
        if (tokenContext.getSpecificChannelId() != null) {
            return tokenContext.getSpecificChannelId();
        }
        if (!affinityPreselect.hasPreferredChannel()) {
            return null;
        }
        int preferredChannelId = affinityPreselect.getPreferredChannelId();
        for (ChannelRuntimeSnapshot candidate : channelCache.getCandidates(effectiveGroup, requestModel)) {
            if (candidate != null && Integer.valueOf(preferredChannelId).equals(candidate.getId())) {
                return preferredChannelId;
            }
        }
        channelAffinityService.clearCurrentIfChannelUnavailable(affinityPreselect);
        return null;
    }

    private String resolveEffectiveGroup(TokenContext tokenContext) {
        if (tokenContext.getTokenGroup() != null && !tokenContext.getTokenGroup().isBlank()) {
            return tokenContext.getTokenGroup().trim();
        }
        UserEntity userEntity = userRepository.findById(tokenContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Token owner is not available"));
        if (userEntity.getUserGroup() == null || userEntity.getUserGroup().isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User group is not configured");
        }
        return userEntity.getUserGroup().trim();
    }

    private Map<String, Integer> buildContextInts(TokenContext tokenContext) {
        Map<String, Integer> context = new LinkedHashMap<>();
        putPositiveInt(context, "id", tokenContext.getUserId());
        putPositiveInt(context, "user_id", tokenContext.getUserId());
        putPositiveInt(context, "token_id", tokenContext.getTokenId());
        putPositiveInt(context, "specific_channel_id", tokenContext.getSpecificChannelId());
        return context;
    }

    private Map<String, String> buildContextStrings(TokenContext tokenContext, String requestModel,
                                                    String effectiveGroup, String requestPath) {
        Map<String, String> context = new LinkedHashMap<>();
        putNonBlank(context, "token_name", tokenContext.getTokenName());
        putNonBlank(context, "group", effectiveGroup);
        putNonBlank(context, "user_group", tokenContext.getUserGroup());
        putNonBlank(context, "token_group", tokenContext.getTokenGroup());
        putNonBlank(context, "request_model", requestModel);
        putNonBlank(context, "request_path", requestPath);
        return context;
    }

    private void putPositiveInt(Map<String, Integer> context, String key, Integer value) {
        if (value != null && value > 0) {
            context.put(key, value);
        }
    }

    private void putNonBlank(Map<String, String> context, String key, String value) {
        if (value != null && !value.isBlank()) {
            context.put(key, value.trim());
        }
    }

    private void ensurePersistenceAvailable() {
        if (!channelRepository.isPersistenceAvailable() || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay routing persistence is not available");
        }
    }
}
