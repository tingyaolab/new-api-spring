package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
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
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

/** 选择图片渠道并构建单次同步调用上下文。 */
@Service
public class ImageRelayContextFactory {

    private final ChannelRoutingService channelRoutingService;
    private final ChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver;
    private final TokenModelAccessService tokenModelAccessService;
    private final RelayRoutingPreparationService relayRoutingPreparationService;

    @Autowired
    public ImageRelayContextFactory(ChannelRoutingService channelRoutingService,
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

    public ImageRelayContextFactory(ChannelRoutingService channelRoutingService, ChannelRepository channelRepository,
                                    UserRepository userRepository, ObjectMapper objectMapper,
                                    ChannelKeyRuntimeService channelKeyRuntimeService,
                                    ChannelDefaultBaseUrlResolver channelDefaultBaseUrlResolver,
                                    TokenModelAccessService tokenModelAccessService) {
        this(channelRoutingService, channelRepository, userRepository, objectMapper, channelKeyRuntimeService,
                channelDefaultBaseUrlResolver, tokenModelAccessService, null);
    }

    public ImageRelayContext build(TokenContext tokenContext, ValidatedImageRelayRequest validatedRequest) {
        return build(tokenContext, validatedRequest, 0, null);
    }

    /** 为上游重试重新选择渠道和运行时密钥。 */
    public ImageRelayContext build(TokenContext tokenContext,
                                   ValidatedImageRelayRequest validatedRequest,
                                   int retryIndex,
                                   AutoGroupRetryState autoGroupRetryState) {
        ensurePersistenceAvailable();
        // 先按用户可见模型路由，再解析渠道映射后的上游模型。
        String requestModel = validatedRequest.getRequest().getModel().trim();
        tokenModelAccessService.validateAllowedModel(tokenContext, requestModel);
        String effectiveGroup = resolveEffectiveGroup(tokenContext);
        RelayRoutePreparation routePreparation = null;
        if (relayRoutingPreparationService != null) {
            routePreparation = relayRoutingPreparationService.prepare(tokenContext, requestModel,
                    validatedRequest.getRequestPath(), validatedRequest.getRootNode(), validatedRequest.getRequestHeaders(),
                    retryIndex, null);
            effectiveGroup = routePreparation.getEffectiveGroup();
        }
        ChannelRouteRequest routeRequest = new ChannelRouteRequest(effectiveGroup, requestModel, retryIndex,
                routePreparation == null ? tokenContext.getSpecificChannelId() : routePreparation.getRequestedChannelId(), null);
        ChannelRuntimeSnapshot selectedRoute = routePreparation == null
                ? channelRoutingService.selectRoute(tokenContext, routeRequest)
                : channelRoutingService.selectRoute(tokenContext, routeRequest, autoGroupRetryState);
        effectiveGroup = selectedRoute.getGroup();
        ChannelEntity selectedChannel = loadSelectedChannel(selectedRoute);
        String upstreamModel = resolveUpstreamModel(selectedRoute, requestModel);
        validateSupportedImageChannel(validatedRequest, selectedChannel, upstreamModel);
        normalizeChannelBaseUrl(selectedChannel);
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(selectedChannel);
        return new ImageRelayContext(
                tokenContext,
                validatedRequest,
                effectiveGroup,
                requestModel,
                upstreamModel,
                toAbilityEntity(selectedRoute),
                selectedChannel,
                keySelection.getKey(),
                keySelection.isMultiKey(),
                routePreparation == null ? com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult.empty()
                        : routePreparation.getAffinityPreselect().withInitialSelectedChannelId(selectedChannel.getId())
        );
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
            // 映射 JSON 无效属于渠道配置问题，不能降级为原始模型调用。
            Map<String, String> modelMapping = objectMapper.readValue(
                    selectedRoute.getModelMapping(), new TypeReference<LinkedHashMap<String, String>>() {
                    }
            );
            String mappedModel = modelMapping.get(requestModel);
            return mappedModel == null || mappedModel.isBlank() ? requestModel : mappedModel.trim();
        } catch (JsonProcessingException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel model mapping is invalid");
        }
    }

    private void validateSupportedImageChannel(ValidatedImageRelayRequest validatedRequest,
                                               ChannelEntity selectedChannel,
                                               String upstreamModel) {
        if ("/v1/images/edits".equals(validatedRequest.getRequestPath())) {
            if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(selectedChannel.getType())) {
                return;
            }
            throw new com.tingyao.ai.newapi.common.error.I18nBusinessException(
                    ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED
            );
        }
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(selectedChannel.getType())
                || Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(selectedChannel.getType())
                || Integer.valueOf(ChannelConstants.TYPE_ALI).equals(selectedChannel.getType())
                || Integer.valueOf(ChannelConstants.TYPE_VOLC_ENGINE).equals(selectedChannel.getType())
                || Integer.valueOf(ChannelConstants.TYPE_REPLICATE).equals(selectedChannel.getType())) {
            return;
        }
        if (!Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(selectedChannel.getType())) {
            throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
        }
        // Go 仅以小写 imagen 前缀进入图像转换分支。
        if (!upstreamModel.startsWith("imagen")) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Vertex AI image generation requires an Imagen model");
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
            // OpenAI 使用默认地址；Vertex 未配置时由 URL 构造器使用区域端点。
            selectedChannel.setBaseUrl(channelDefaultBaseUrlResolver.resolveDefault(selectedChannel.getType()));
        }
    }

    private void ensurePersistenceAvailable() {
        if (!channelRepository.isPersistenceAvailable() || !userRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay routing persistence is not available");
        }
    }
}
