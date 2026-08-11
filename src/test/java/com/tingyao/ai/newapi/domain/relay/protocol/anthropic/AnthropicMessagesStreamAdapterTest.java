package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.anthropic.AnthropicNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.vertex.VertexClaudeNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.AnthropicToOpenAiChatRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToGeminiRequestConverter;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnthropicMessagesStreamAdapterTest {

    @Test
    void delegatesNativeAnthropicChannelWithoutConversion() {
        AnthropicNativeAdapter nativeAdapter = mock(AnthropicNativeAdapter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_ANTHROPIC);
        RelayStreamUpstreamResponse expectedResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK, new HttpHeaders(), "{}", "test", "request-1");
        when(nativeAdapter.openStream(relayContext)).thenReturn(expectedResponse);
        AnthropicMessagesStreamAdapter adapter = new AnthropicMessagesStreamAdapter(
                nativeAdapter,
                mock(VertexClaudeNativeAdapter.class),
                mock(OpenAiCompatibleAdapter.class),
                mock(GeminiNativeAdapter.class),
                mock(AnthropicToOpenAiChatRequestConverter.class),
                mock(OpenAiChatToGeminiRequestConverter.class)
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(nativeAdapter).openStream(relayContext);
    }

    @Test
    void convertsOpenAiChannelRequestBeforeOpeningStream() {
        OpenAiCompatibleAdapter openAiAdapter = mock(OpenAiCompatibleAdapter.class);
        AnthropicToOpenAiChatRequestConverter requestConverter = mock(AnthropicToOpenAiChatRequestConverter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_OPENAI);
        ObjectNode convertedRequest = new ObjectMapper().createObjectNode();
        RelayStreamUpstreamResponse expectedResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK, new HttpHeaders(), "{}", "test", "request-2");
        when(requestConverter.convert(relayContext)).thenReturn(convertedRequest);
        when(openAiAdapter.openStream(relayContext, convertedRequest)).thenReturn(expectedResponse);
        AnthropicMessagesStreamAdapter adapter = new AnthropicMessagesStreamAdapter(
                mock(AnthropicNativeAdapter.class),
                mock(VertexClaudeNativeAdapter.class),
                openAiAdapter,
                mock(GeminiNativeAdapter.class),
                requestConverter,
                mock(OpenAiChatToGeminiRequestConverter.class)
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(openAiAdapter).openStream(relayContext, convertedRequest);
    }

    @Test
    void convertsGeminiChannelRequestBeforeOpeningStream() {
        GeminiNativeAdapter geminiAdapter = mock(GeminiNativeAdapter.class);
        AnthropicToOpenAiChatRequestConverter requestConverter = mock(AnthropicToOpenAiChatRequestConverter.class);
        OpenAiChatToGeminiRequestConverter geminiRequestConverter = mock(OpenAiChatToGeminiRequestConverter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_GEMINI);
        ObjectNode openAiRequest = new ObjectMapper().createObjectNode();
        ObjectNode geminiRequest = new ObjectMapper().createObjectNode();
        RelayStreamUpstreamResponse expectedResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK, new HttpHeaders(), "{}", "test", "request-3");
        when(requestConverter.convert(relayContext)).thenReturn(openAiRequest);
        when(geminiRequestConverter.convert(relayContext, openAiRequest)).thenReturn(geminiRequest);
        when(geminiAdapter.openGenerateContentStream(relayContext, geminiRequest)).thenReturn(expectedResponse);
        AnthropicMessagesStreamAdapter adapter = new AnthropicMessagesStreamAdapter(
                mock(AnthropicNativeAdapter.class),
                mock(VertexClaudeNativeAdapter.class),
                mock(OpenAiCompatibleAdapter.class),
                geminiAdapter,
                requestConverter,
                geminiRequestConverter
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(geminiAdapter).openGenerateContentStream(relayContext, geminiRequest);
    }

    @Test
    void delegatesVertexAiChannelToVertexClaudeAdapter() {
        VertexClaudeNativeAdapter vertexClaudeNativeAdapter = mock(VertexClaudeNativeAdapter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_VERTEX_AI);
        RelayStreamUpstreamResponse expectedResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK, new HttpHeaders(), "{}", "test", "request-4");
        when(vertexClaudeNativeAdapter.openStream(relayContext)).thenReturn(expectedResponse);
        AnthropicMessagesStreamAdapter adapter = new AnthropicMessagesStreamAdapter(
                mock(AnthropicNativeAdapter.class),
                vertexClaudeNativeAdapter,
                mock(OpenAiCompatibleAdapter.class),
                mock(GeminiNativeAdapter.class),
                mock(AnthropicToOpenAiChatRequestConverter.class),
                mock(OpenAiChatToGeminiRequestConverter.class)
        );

        RelayStreamUpstreamResponse response = adapter.openStream(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(vertexClaudeNativeAdapter).openStream(relayContext);
    }

    private RelayContext relayContext(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(channelType);
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getSelectedChannel()).thenReturn(channel);
        return relayContext;
    }
}
