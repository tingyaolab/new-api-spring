package com.tingyao.ai.newapi.domain.task.routing;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeySelection;
import com.tingyao.ai.newapi.domain.task.origin.TaskOriginResolution;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 为 remix 等原任务派生请求构造锁定渠道上下文。 */
@Service
public class TaskLockedRouteContextFactory {

    private final UserRepository userRepository;
    private final ChannelKeyRuntimeService channelKeyRuntimeService;
    private final ObjectMapper objectMapper;

    public TaskLockedRouteContextFactory(UserRepository userRepository,
                                         ChannelKeyRuntimeService channelKeyRuntimeService,
                                         ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.channelKeyRuntimeService = channelKeyRuntimeService;
        this.objectMapper = objectMapper;
    }

    /**
     * 原渠道必须保持锁定，确保上游能访问原视频资源，不能重新走普通模型路由。
     */
    public TaskRouteContext build(TokenContext tokenContext, TaskOriginResolution originResolution) {
        if (tokenContext == null || tokenContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        if (originResolution == null || originResolution.getLockedChannel() == null
                || originResolution.getOriginModelName() == null || originResolution.getOriginModelName().isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Locked task route is incomplete");
        }
        String originModelName = originResolution.getOriginModelName().trim();
        String upstreamModelName = resolveUpstreamModel(originResolution.getLockedChannel().getModelMapping(), originModelName);
        ChannelKeySelection keySelection = channelKeyRuntimeService.select(originResolution.getLockedChannel());
        return new TaskRouteContext(resolveEffectiveGroup(tokenContext), originModelName, upstreamModelName,
                originResolution.getLockedChannel(), keySelection.getKey(), keySelection.isMultiKey());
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

    private String resolveUpstreamModel(String modelMapping, String originModelName) {
        if (modelMapping == null || modelMapping.isBlank()) {
            return originModelName;
        }
        try {
            Map<String, String> mappings = objectMapper.readValue(modelMapping, new TypeReference<LinkedHashMap<String, String>>() {
            });
            String mappedModel = mappings.get(originModelName);
            return mappedModel == null || mappedModel.isBlank() ? originModelName : mappedModel.trim();
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Channel model mapping is invalid");
        }
    }
}
