package com.tingyao.ai.newapi.domain.relay.image.dispatch;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.VertexImagenRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.ali.AliImageRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.openai.OpenAiImageRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.replicate.ReplicateImageRelayClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

/** 按 Go 渠道类型分派图片生成协议客户端。 */
@Component
public class ImageGenerationRelayDispatcher {

    private final VertexImagenRelayClient vertexImagenRelayClient;
    private final OpenAiImageRelayClient openAiImageRelayClient;
    private final AliImageRelayClient aliImageRelayClient;
    private final ReplicateImageRelayClient replicateImageRelayClient;

    public ImageGenerationRelayDispatcher(VertexImagenRelayClient vertexImagenRelayClient,
                                          OpenAiImageRelayClient openAiImageRelayClient,
                                          AliImageRelayClient aliImageRelayClient,
                                          ReplicateImageRelayClient replicateImageRelayClient) {
        this.vertexImagenRelayClient = vertexImagenRelayClient;
        this.openAiImageRelayClient = openAiImageRelayClient;
        this.aliImageRelayClient = aliImageRelayClient;
        this.replicateImageRelayClient = replicateImageRelayClient;
    }

    public RelayHttpResponse dispatch(ImageRelayContext imageRelayContext) {
        Integer channelType = imageRelayContext.getSelectedChannel().getType();
        // OpenAI、Azure 与火山方舟共享 OpenAI 图片协议。
        if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_VOLC_ENGINE).equals(channelType)) {
            return openAiImageRelayClient.invoke(imageRelayContext);
        }
        if (Integer.valueOf(ChannelConstants.TYPE_VERTEX_AI).equals(channelType)) {
            return vertexImagenRelayClient.invoke(imageRelayContext);
        }
        // Ali 使用 DashScope 同步或异步原生协议。
        if (Integer.valueOf(ChannelConstants.TYPE_ALI).equals(channelType)) {
            return aliImageRelayClient.invoke(imageRelayContext);
        }
        // Replicate 使用 prediction 同步等待协议。
        if (Integer.valueOf(ChannelConstants.TYPE_REPLICATE).equals(channelType)) {
            return replicateImageRelayClient.invoke(imageRelayContext);
        }
        throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
