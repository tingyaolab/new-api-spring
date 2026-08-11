package com.tingyao.ai.newapi.domain.channel.disable;

import com.tingyao.ai.newapi.bootstrap.init.task.ChannelDisableExecutorBootstrap;
import com.tingyao.ai.newapi.common.error.ChannelUpstreamException;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
/**
 * 渠道自动禁用统一触发入口
 * 对齐 Go controller/relay.go processChannelError + gopool.Go(DisableChannel)
 * 供 OpenAI / Gemini / Audio 等 orchestrator 在失败分支复用，避免重复实现构造+提交逻辑
 */
@Service
public class ChannelDisableTrigger {

    private static final Logger log = LoggerFactory.getLogger(ChannelDisableTrigger.class);

    private final ChannelRuntimeGovernanceService channelRuntimeGovernanceService;
    private final ChannelDisableExecutorBootstrap channelDisableExecutorBootstrap;

    public ChannelDisableTrigger(ChannelRuntimeGovernanceService channelRuntimeGovernanceService,
                                 ChannelDisableExecutorBootstrap channelDisableExecutorBootstrap) {
        this.channelRuntimeGovernanceService = channelRuntimeGovernanceService;
        this.channelDisableExecutorBootstrap = channelDisableExecutorBootstrap;
    }

    /**
     * 从 RuntimeException 中提取上游状态与错误类型，异步提交禁用判定
     * ChannelUpstreamException 携带 upstreamStatusCode / errorType / skipRetry；
     * 其他 RuntimeException 仅带 message，交给关键字/errorType 分支判定
     */
    public void triggerAsync(ChannelEntity channel, boolean multiKey, String usingKey, RuntimeException exception) {
        if (channel == null || channel.getId() == null) {
            return;
        }
        ChannelDisableContext context = buildFromException(channel, multiKey, usingKey, exception);
        submit(context, exception.getMessage());
    }

    /**
     * 上游响应非 2xx 场景的显式触发入口
     * Go 侧 newAPIError != nil 会命中同一个 processChannelError，此处等价接入
     */
    public void triggerAsyncOnUpstreamStatus(ChannelEntity channel, boolean multiKey, String usingKey,
                                             int upstreamStatusCode, String upstreamErrorBody) {
        if (channel == null || channel.getId() == null) {
            return;
        }
        ChannelDisableContext context = ChannelDisableContext.builder()
                .channelId(channel.getId())
                .channelType(channel.getType())
                .channelName(channel.getName())
                // ChannelEntity.autoBan==1 表示允许自动禁用，与 Go channel.AutoBan 语义一致
                .autoBan(channel.getAutoBan() != null && channel.getAutoBan() == 1)
                .multiKey(multiKey)
                .usingKey(usingKey)
                .upstreamStatusCode(upstreamStatusCode)
                .errorMessage(upstreamErrorBody)
                .build();
        submit(context, upstreamErrorBody);
    }

    private ChannelDisableContext buildFromException(ChannelEntity channel, boolean multiKey, String usingKey,
                                                     RuntimeException exception) {
        ChannelDisableContext.Builder builder = ChannelDisableContext.builder()
                .channelId(channel.getId())
                .channelType(channel.getType())
                .channelName(channel.getName())
                .autoBan(channel.getAutoBan() != null && channel.getAutoBan() == 1)
                .multiKey(multiKey)
                .usingKey(usingKey)
                .errorMessage(exception.getMessage());
        if (exception instanceof ChannelUpstreamException upstream) {
            builder.upstreamStatusCode(upstream.getUpstreamStatusCode())
                    .upstreamErrorType(upstream.getUpstreamErrorType())
                    .skipRetry(upstream.isSkipRetry());
        }
        return builder.build();
    }

    private void submit(ChannelDisableContext context, String rawReason) {
        // autoBan=false 时不进入禁用判定，与 Go processChannelError 中 channelError.AutoBan 分支等价
        if (!context.isAutoBan()) {
            return;
        }
        String reason = rawReason == null ? "unknown upstream error" : rawReason;
        channelDisableExecutorBootstrap.submit(() -> {
            try {
                channelRuntimeGovernanceService.handleChannelError(context, reason);
            } catch (RuntimeException handleException) {
                log.warn("Channel auto disable task failed, channelId={}, reason={}",
                        context.getChannelId(),
                        handleException.getMessage());
            }
        });
    }
}
