package com.tingyao.ai.newapi.domain.task.routing;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRouteRequest;
import com.tingyao.ai.newapi.domain.relay.route.ChannelRoutingService;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupRetryState;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutePreparation;
import com.tingyao.ai.newapi.domain.relay.route.RelayRoutingPreparationService;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.token.access.TokenModelAccessService;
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
public class TaskRouteContextFactory {

    private static final String GEMINI_DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com";

    private final ChannelRoutingService channelRoutingService;
    private final ChannelRepository channelRepository;
    private final UserRepository userRepository;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final ObjectMapper objectMapper;
    private final TokenModelAccessService tokenModelAccessService;
    private final RelayRoutingPreparationService relayRoutingPreparationService;

    @Autowired
    public TaskRouteContextFactory(ChannelRoutingService channelRoutingService,
                                   ChannelRepository channelRepository,
                                   UserRepository userRepository,
                                   ChannelKeyRuntimeService channelKeyRuntimeService,
                                   ObjectMapper objectMapper,
                                   TokenModelAccessService tokenModelAccessService,
                                   RelayRoutingPreparationService relayRoutingPreparationService) {
        this.channelRoutingService = channelRoutingService;
        this.channelRepository = channelRepository;
        this.userRepository = userRepository;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.objectMapper = objectMapper;
        this.tokenModelAccessService = tokenModelAccessService;
        this.relayRoutingPreparationService = relayRoutingPreparationService;
    }

    public TaskRouteContextFactory(ChannelRoutingService channelRoutingService, ChannelRepository channelRepository,
                                   UserRepository userRepository, ChannelKeyRuntimeService channelKeyRuntimeService,
                                   ObjectMapper objectMapper, TokenModelAccessService tokenModelAccessService) {
        this(channelRoutingService, channelRepository, userRepository, channelKeyRuntimeService, objectMapper,
                tokenModelAccessService, null);
    }

    /** 为指定任务平台建立渠道和密钥的运行时快照。 */
    public TaskRouteContext build(TokenContext tokenContext, String modelName, int channelType) {
        return build(tokenContext, modelName, Integer.valueOf(channelType));
    }

    /** 按 Go 任务选路语义在当前模型的全部渠道中选择平台。 */
    public TaskRouteContext build(TokenContext tokenContext, String modelName) {
        return build(tokenContext, modelName, 0, null);
    }

    /** 为任务提交重试重新选择渠道和运行时密钥。 */
    public TaskRouteContext build(TokenContext tokenContext, String modelName,
                                  int retryIndex, AutoGroupRetryState autoGroupRetryState) {
        return build(tokenContext, modelName, null, retryIndex, autoGroupRetryState, null);
    }

    public TaskRouteContext build(TokenContext tokenContext, String modelName, TaskSubmitRequest request,
                                  int retryIndex, AutoGroupRetryState autoGroupRetryState) {
        return build(tokenContext, modelName, null, retryIndex, autoGroupRetryState, request);
    }

    private TaskRouteContext build(TokenContext tokenContext, String modelName, Integer channelType) {
        return build(tokenContext, modelName, channelType, 0, null, null);
    }

    private TaskRouteContext build(TokenContext tokenContext, String modelName, Integer channelType,
                                   int retryIndex, AutoGroupRetryState autoGroupRetryState, TaskSubmitRequest request) {
        // 任务选路不复用聊天请求对象，只消费模型和 token 授权信息。
        validateTokenAndModel(tokenContext, modelName);
        String originModelName = modelName.trim();
        String effectiveGroup = resolveEffectiveGroup(tokenContext);
        RelayRoutePreparation routePreparation = null;
        if (relayRoutingPreparationService != null && request != null) {
            routePreparation = relayRoutingPreparationService.prepare(tokenContext, originModelName,
                    request.getRequestPath(), parseRequestBody(request), request.getHeaders(), retryIndex, null);
            effectiveGroup = routePreparation.getEffectiveGroup();
        }
        ChannelRouteRequest routeRequest = new ChannelRouteRequest(effectiveGroup, originModelName, retryIndex,
                routePreparation == null ? tokenContext.getSpecificChannelId() : routePreparation.getRequestedChannelId(), channelType);
        ChannelRuntimeSnapshot selectedRoute = routePreparation == null
                ? channelRoutingService.selectRoute(tokenContext, routeRequest)
                : channelRoutingService.selectRoute(tokenContext, routeRequest, autoGroupRetryState);
        effectiveGroup = selectedRoute.getGroup();
        ChannelEntity selectedChannel = loadSelectedChannel(selectedRoute);
        // 渠道实体需在分发后重新读取，防止使用已经禁用的缓存候选项。
        normalizeBaseUrl(selectedChannel);
        String upstreamModelName = resolveUpstreamModel(selectedRoute, originModelName);
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(selectedChannel);
        return new TaskRouteContext(effectiveGroup, originModelName, upstreamModelName, selectedChannel,
                keySelection.getKey(), keySelection.isMultiKey(), routePreparation == null
                ? com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult.empty()
                : routePreparation.getAffinityPreselect().withInitialSelectedChannelId(selectedChannel.getId()));
    }

    private com.fasterxml.jackson.databind.JsonNode parseRequestBody(TaskSubmitRequest request) {
        try { return objectMapper.readTree(request.getBodyBytes()); }
        catch (Exception exception) { return objectMapper.createObjectNode(); }
    }

    private void validateTokenAndModel(TokenContext tokenContext, String modelName) {
        if (tokenContext == null || tokenContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        if (modelName == null || modelName.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Task model is required");
        }
        tokenModelAccessService.validateAllowedModel(tokenContext, modelName.trim());
    }

    private String resolveEffectiveGroup(TokenContext tokenContext) {
        // Token 分组优先于用户分组，与同步 Relay 保持相同授权边界。
        if (tokenContext.getTokenGroup() != null && !tokenContext.getTokenGroup().isBlank()) {
            return tokenContext.getTokenGroup().trim();
        }
        UserEntity user = userRepository.findById(tokenContext.getUserId())
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Token owner is not available"));
        if (user.getUserGroup() == null || user.getUserGroup().isBlank()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "User group is not configured");
        }
        return user.getUserGroup().trim();
    }

    private ChannelEntity loadSelectedChannel(ChannelRuntimeSnapshot selectedRoute) {
        if (selectedRoute == null || selectedRoute.getId() == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Selected task channel is missing");
        }
        Map<Integer, ChannelEntity> channels = channelRepository.mapEnabledChannelsByIds(List.of(selectedRoute.getId()));
        ChannelEntity channel = channels.get(selectedRoute.getId());
        if (channel == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Selected task channel is no longer available");
        }
        return channel;
    }

    private String resolveUpstreamModel(ChannelRuntimeSnapshot selectedRoute, String originModelName) {
        // 映射只影响上游调用，计费和任务属性仍保留原始模型名。
        if (selectedRoute.getModelMapping() == null || selectedRoute.getModelMapping().isBlank()) {
            return originModelName;
        }
        try {
            Map<String, String> mappings = objectMapper.readValue(selectedRoute.getModelMapping(), new TypeReference<LinkedHashMap<String, String>>() {
            });
            String mappedModel = mappings.get(originModelName);
            return mappedModel == null || mappedModel.isBlank() ? originModelName : mappedModel.trim();
        } catch (JsonProcessingException exception) {
            // 非法映射属于渠道配置错误，不能静默回退到原模型。
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel model mapping is invalid");
        }
    }

    private void normalizeBaseUrl(ChannelEntity selectedChannel) {
        // 与 Go 渠道默认地址表一致，Gemini 未配置地址时不使用 OpenAI 默认地址。
        if (selectedChannel.getType() != null
                && selectedChannel.getType() == ChannelConstants.TYPE_GEMINI
                && (selectedChannel.getBaseUrl() == null || selectedChannel.getBaseUrl().isBlank())) {
            selectedChannel.setBaseUrl(GEMINI_DEFAULT_BASE_URL);
        }
    }
}
