package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelCache;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelRuntimeSnapshot;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ChannelRoutingService {

    private final ChannelCache channelCache;
    private final ChannelSelectionPolicy channelSelectionPolicy;
    private final AutoGroupResolver autoGroupResolver;
    private final ChannelRepository channelRepository;

    public ChannelRoutingService(ChannelCache channelCache,
                                 ChannelSelectionPolicy channelSelectionPolicy,
                                 AutoGroupResolver autoGroupResolver,
                                 ChannelRepository channelRepository) {
        this.channelCache = channelCache;
        this.channelSelectionPolicy = channelSelectionPolicy;
        this.autoGroupResolver = autoGroupResolver;
        this.channelRepository = channelRepository;
    }

    public ChannelRuntimeSnapshot selectRoute(TokenContext tokenContext, ChannelRouteRequest routeRequest) {
        return selectRoute(tokenContext, routeRequest, null);
    }

    /** 所有 Relay 协议通过同一入口展开 auto 分组，实际分组由返回快照携带。 */
    public ChannelRuntimeSnapshot selectRoute(TokenContext tokenContext,
                                              ChannelRouteRequest routeRequest,
                                              AutoGroupRetryState retryState) {
        validateRouteRequest(routeRequest);
        if (!"auto".equals(routeRequest.getGroup()) || routeRequest.getRequestedChannelId() != null) {
            return selectRoute(routeRequest);
        }
        if (tokenContext == null) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
        List<String> autoGroups = autoGroupResolver.resolveForUser(tokenContext.getUserGroup());
        AutoGroupRetryState effectiveRetryState = retryState == null ? new AutoGroupRetryState() : retryState;
        while (effectiveRetryState.getGroupIndex() < autoGroups.size()) {
            ChannelRouteRequest groupRequest = new ChannelRouteRequest(
                    autoGroups.get(effectiveRetryState.getGroupIndex()),
                    routeRequest.getModelName(),
                    effectiveRetryState.getGroupRetryIndex(),
                    null,
                    routeRequest.getChannelType()
            );
            try {
                return selectRoute(groupRequest);
            } catch (BusinessException exception) {
                if (!ErrorCode.NOT_FOUND.equals(exception.getErrorCode())) {
                    throw exception;
                }
                // 当前分组没有候选渠道时，Go 会立即继续下一个用户可用 AutoGroup。
                effectiveRetryState.moveToNextGroup();
            }
        }
        throw new I18nBusinessException(ErrorCode.NOT_FOUND, I18nMessageKeys.DISTRIBUTOR_NO_AVAILABLE_CHANNEL);
    }

    public ChannelRuntimeSnapshot selectRoute(ChannelRouteRequest routeRequest) {
        validateRouteRequest(routeRequest);
        if (routeRequest.getRequestedChannelId() != null) {
            return selectSpecifiedRoute(routeRequest);
        }

        List<ChannelRuntimeSnapshot> candidates = channelCache.getCandidates(
                routeRequest.getGroup(),
                routeRequest.getModelName()
        );
        if (candidates.isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Model not found");
        }

        ChannelRuntimeSnapshot selectedChannel = channelSelectionPolicy.select(candidates, routeRequest);
        if (selectedChannel == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, buildNoCandidateMessage(routeRequest));
        }
        return selectedChannel;
    }

    /** 指定渠道不依赖 ability，用于管理员强制诊断和路由。 */
    private ChannelRuntimeSnapshot selectSpecifiedRoute(ChannelRouteRequest routeRequest) {
        ChannelEntity channel = channelRepository.findById(routeRequest.getRequestedChannelId())
                .orElseThrow(() -> new I18nBusinessException(
                        ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.DISTRIBUTOR_INVALID_CHANNEL_ID));
        if (!Integer.valueOf(ChannelConstants.STATUS_ENABLED).equals(channel.getStatus())) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.DISTRIBUTOR_CHANNEL_DISABLED);
        }
        return new ChannelRuntimeSnapshot(
                channel.getId(),
                channel.getType(),
                channel.getName(),
                channel.getBaseUrl(),
                routeRequest.getModelName(),
                routeRequest.getGroup(),
                channel.getPriority(),
                channel.getWeight(),
                channel.getModelMapping(),
                channel.getStatusCodeMapping(),
                channel.getParamOverride(),
                channel.getHeaderOverride(),
                channel.getSettings()
        );
    }

    private void validateRouteRequest(ChannelRouteRequest routeRequest) {
        if (routeRequest == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Route request is required");
        }
        if (routeRequest.getGroup() == null || routeRequest.getGroup().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Route group is required");
        }
        if (routeRequest.getModelName() == null || routeRequest.getModelName().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Route model is required");
        }
    }

    private String buildNoCandidateMessage(ChannelRouteRequest routeRequest) {
        if (routeRequest.getRequestedChannelId() != null) {
            return "Requested channel is not available for model";
        }
        return "No enabled channel is available for model";
    }
}
