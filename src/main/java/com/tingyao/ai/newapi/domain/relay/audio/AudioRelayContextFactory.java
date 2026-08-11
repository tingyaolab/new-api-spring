package com.tingyao.ai.newapi.domain.relay.audio;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutePreparation;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutingPreparationService;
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
import org.springframework.beans.factory.annotation.Autowired;
@Service
public class AudioRelayContextFactory {

    private final ChannelRoutingService channelRoutingService;
    private final ChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver;
    private final TokenModelAccessService tokenModelAccessService;
    private final RelayRoutingPreparationService relayRoutingPreparationService;

    @Autowired
    public AudioRelayContextFactory(ChannelRoutingService channelRoutingService,
                                    ChannelRepository channelRepository,
                                    UserRepository userRepository,
                                    ObjectMapper objectMapper,
                                    ChannelKeyRuntimeService channelKeyRuntimeService,
                                    ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver,
                                    TokenModelAccessService tokenModelAccessService,
                                    RelayRoutingPreparationService relayRoutingPreparationService) {
        this.channelRoutingService = channelRoutingService;
        this.channelRepository = channelRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.channelDefaultBaseUrlResolver = channelDefaultBaseUrlResolver;
        this.tokenModelAccessService = tokenModelAccessService;
        this.relayRoutingPreparationService = relayRoutingPreparationService;
    }

    public AudioRelayContextFactory(ChannelRoutingService channelRoutingService, ChannelRepository channelRepository,
                                    UserRepository userRepository, ObjectMapper objectMapper,
                                    ChannelKeyRuntimeService channelKeyRuntimeService,
                                    ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver,
                                    TokenModelAccessService tokenModelAccessService) {
        this(channelRoutingService, channelRepository, userRepository, objectMapper, channelKeyRuntimeService,
                channelDefaultBaseUrlResolver, tokenModelAccessService, null);
    }

    public AudioRelayContext build(TokenContext tokenContext, ValidatedAudioRelayRequest validatedRequest) {
        return build(tokenContext, validatedRequest, 0, null);
    }

    /** 为上游重试重新选择渠道和运行时密钥。 */
    public AudioRelayContext build(TokenContext tokenContext,
                                   ValidatedAudioRelayRequest validatedRequest,
                                   int retryIndex,
                                   AutoGroupRetryState autoGroupRetryState) {
        ensurePersistenceAvailable();
        String requestModel = validatedRequest.getModel().trim();
        tokenModelAccessService.validateAllowedModel(tokenContext, requestModel);
        String effectiveGroup = resolveEffectiveGroup(tokenContext);
        RelayRoutePreparation routePreparation = null;
        if (relayRoutingPreparationService != null) {
            routePreparation = relayRoutingPreparationService.prepare(tokenContext, requestModel,
                    resolveRequestPath(validatedRequest), parseRequestBody(validatedRequest),
                    validatedRequest.getRequestHeaders(), retryIndex, null);
            effectiveGroup = routePreparation.getEffectiveGroup();
        }
        ChannelRouteRequest routeRequest = new ChannelRouteRequest(
                effectiveGroup,
                requestModel,
                retryIndex,
                routePreparation == null ? tokenContext.getSpecificChannelId() : routePreparation.getRequestedChannelId(),
                null
        );
        // 首次选路沿用标准入口；仅重试时传递 auto 分组状态，与图片和任务链路保持一致。
        ChannelRuntimeSnapshot selectedRoute = routePreparation == null
                ? channelRoutingService.selectRoute(tokenContext, routeRequest)
                : channelRoutingService.selectRoute(tokenContext, routeRequest, autoGroupRetryState);
        effectiveGroup = selectedRoute.getGroup();
        ChannelEntity selectedChannel = loadSelectedChannel(selectedRoute);
        normalizeChannelBaseUrl(selectedChannel);
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(selectedChannel);
        return new AudioRelayContext(
                tokenContext,
                validatedRequest,
                effectiveGroup,
                requestModel,
                resolveUpstreamModel(selectedRoute, requestModel),
                toAbilityEntity(selectedRoute),
                selectedChannel,
                keySelection.getKey(),
                keySelection.isMultiKey(),
                routePreparation == null ? com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult.empty()
                        : routePreparation.getAffinityPreselect().withInitialSelectedChannelId(selectedChannel.getId())
        );
    }

    private com.fasterxml.jackson.databind.JsonNode parseRequestBody(ValidatedAudioRelayRequest request) {
        try { return request.getJsonBody() == null || request.getJsonBody().isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(request.getJsonBody()); }
        catch (JsonProcessingException exception) { return objectMapper.createObjectNode(); }
    }

    private String resolveRequestPath(ValidatedAudioRelayRequest request) {
        return switch (request.getRelayMode()) { case SPEECH -> "/v1/audio/speech"; case TRANSCRIPTION -> "/v1/audio/transcriptions"; case TRANSLATION -> "/v1/audio/translations"; };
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

    private ChannelEntity loadSelectedChannel(ChannelRuntimeSnapshot selectedRoute) {
        if (selectedRoute.getId() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Selected channel id is missing");
        }
        ChannelEntity selectedChannel = channelRepository.mapEnabledChannelsByIds(List.of(selectedRoute.getId()))
                .get(selectedRoute.getId());
        if (selectedChannel == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Selected channel is no longer available");
        }
        return selectedChannel;
    }

    private String resolveUpstreamModel(ChannelRuntimeSnapshot selectedRoute, String requestModel) {
        if (selectedRoute.getModelMapping() == null || selectedRoute.getModelMapping().isBlank()) {
            return requestModel;
        }
        try {
            Map<String, String> modelMapping = objectMapper.readValue(
                    selectedRoute.getModelMapping(),
                    new TypeReference<LinkedHashMap<String, String>>() {
                    }
            );
            String mappedModel = modelMapping.get(requestModel);
            return mappedModel == null || mappedModel.isBlank() ? requestModel : mappedModel.trim();
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel model mapping is invalid");
        }
    }

    private AbilityEntity toAbilityEntity(ChannelRuntimeSnapshot selectedRoute) {
        AbilityEntity abilityEntity = new AbilityEntity();
        abilityEntity.setAbilityGroup(selectedRoute.getGroup());
        abilityEntity.setModel(selectedRoute.getModel());
        abilityEntity.setChannelId(selectedRoute.getId());
        abilityEntity.setEnabled(true);
        abilityEntity.setPriority(selectedRoute.getPriority());
        abilityEntity.setWeight(selectedRoute.getWeight());
        return abilityEntity;
    }

    private void normalizeChannelBaseUrl(ChannelEntity selectedChannel) {
        if (selectedChannel.getBaseUrl() == null || selectedChannel.getBaseUrl().isBlank()) {
            selectedChannel.setBaseUrl(channelDefaultBaseUrlResolver.resolveDefault(selectedChannel.getType()));
        }
    }

    private void ensurePersistenceAvailable() {
        if (!channelRepository.isPersistenceAvailable() || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay routing persistence is not available");
        }
    }
}
