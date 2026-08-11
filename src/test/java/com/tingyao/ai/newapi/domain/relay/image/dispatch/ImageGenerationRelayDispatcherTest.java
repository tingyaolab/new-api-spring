package com.tingyao.ai.newapi.domain.relay.image.dispatch;

import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.image.VertexImagenRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.ali.AliImageRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.openai.OpenAiImageRelayClient;
import com.tingyao.ai.newapi.domain.relay.image.replicate.ReplicateImageRelayClient;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ImageGenerationRelayDispatcherTest {

    @Test
    void shouldDispatchGenerationByChannelType() {
        VertexImagenRelayClient vertexClient = mock(VertexImagenRelayClient.class);
        OpenAiImageRelayClient openAiClient = mock(OpenAiImageRelayClient.class);
        AliImageRelayClient aliClient = mock(AliImageRelayClient.class);
        ReplicateImageRelayClient replicateClient = mock(ReplicateImageRelayClient.class);
        ImageGenerationRelayDispatcher dispatcher = new ImageGenerationRelayDispatcher(
                vertexClient, openAiClient, aliClient, replicateClient
        );
        ImageRelayContext openAiContext = context(ChannelConstants.TYPE_OPENAI);
        ImageRelayContext azureContext = context(ChannelConstants.TYPE_AZURE);
        ImageRelayContext volcContext = context(ChannelConstants.TYPE_VOLC_ENGINE);
        ImageRelayContext aliContext = context(ChannelConstants.TYPE_ALI);
        ImageRelayContext replicateContext = context(ChannelConstants.TYPE_REPLICATE);
        ImageRelayContext vertexContext = context(ChannelConstants.TYPE_VERTEX_AI);

        dispatcher.dispatch(openAiContext);
        dispatcher.dispatch(azureContext);
        dispatcher.dispatch(volcContext);
        dispatcher.dispatch(aliContext);
        dispatcher.dispatch(replicateContext);
        dispatcher.dispatch(vertexContext);

        verify(openAiClient).invoke(openAiContext);
        verify(openAiClient).invoke(azureContext);
        verify(openAiClient).invoke(volcContext);
        verify(aliClient).invoke(aliContext);
        verify(replicateClient).invoke(replicateContext);
        verify(vertexClient).invoke(vertexContext);
    }

    private ImageRelayContext context(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(channelType);
        return new ImageRelayContext(null, null, "default", "model", "model", null, channel, "key");
    }
}
