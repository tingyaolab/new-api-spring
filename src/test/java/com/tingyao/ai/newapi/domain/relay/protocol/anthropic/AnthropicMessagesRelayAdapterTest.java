package com.tingyao.ai.newapi.domain.relay.protocol.anthropic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.anthropic.AnthropicNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.gemini.GeminiNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.vertex.VertexClaudeNativeAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.AnthropicToOpenAiChatRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.GeminiToOpenAiChatResponseConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToGeminiRequestConverter;
import com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter.OpenAiChatToAnthropicResponseConverter;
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

class AnthropicMessagesRelayAdapterTest {

    @Test
    void delegatesAnthropicChannelToNativeAdapter() {
        AnthropicNativeAdapter nativeAdapter = mock(AnthropicNativeAdapter.class);
        RelayHttpResponse expectedResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{}", "request-1");
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_ANTHROPIC);
        when(nativeAdapter.invoke(relayContext)).thenReturn(expectedResponse);
        AnthropicMessagesRelayAdapter adapter = new AnthropicMessagesRelayAdapter(
                nativeAdapter,
                mock(VertexClaudeNativeAdapter.class),
                mock(OpenAiCompatibleAdapter.class),
                mock(GeminiNativeAdapter.class),
                mock(AnthropicToOpenAiChatRequestConverter.class),
                mock(OpenAiChatToGeminiRequestConverter.class),
                mock(GeminiToOpenAiChatResponseConverter.class),
                mock(OpenAiChatToAnthropicResponseConverter.class)
        );

        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(nativeAdapter).invoke(relayContext);
    }

    @Test
    void convertsOpenAiSuccessResponseBackToClaude() {
        AnthropicNativeAdapter nativeAdapter = mock(AnthropicNativeAdapter.class);
        OpenAiCompatibleAdapter openAiAdapter = mock(OpenAiCompatibleAdapter.class);
        AnthropicToOpenAiChatRequestConverter requestConverter = mock(AnthropicToOpenAiChatRequestConverter.class);
        OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter = mock(OpenAiChatToGeminiRequestConverter.class);
        GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter = mock(GeminiToOpenAiChatResponseConverter.class);
        OpenAiChatToAnthropicResponseConverter responseConverter = mock(OpenAiChatToAnthropicResponseConverter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_OPENAI);
        ObjectNode convertedRequest = new ObjectMapper().createObjectNode();
        RelayHttpResponse upstreamResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"choices\":[]}", "request-2");
        RelayHttpResponse convertedResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{\"type\":\"message\"}", "request-2");
        when(requestConverter.convert(relayContext)).thenReturn(convertedRequest);
        when(openAiAdapter.invoke(relayContext, convertedRequest)).thenReturn(upstreamResponse);
        when(responseConverter.convert(upstreamResponse)).thenReturn(convertedResponse);
        AnthropicMessagesRelayAdapter adapter = new AnthropicMessagesRelayAdapter(
                nativeAdapter, mock(VertexClaudeNativeAdapter.class), openAiAdapter, mock(GeminiNativeAdapter.class), requestConverter,
                openAiChatToGeminiRequestConverter, geminiToOpenAiChatResponseConverter, responseConverter);

        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(convertedResponse);
        verify(openAiAdapter).invoke(relayContext, convertedRequest);
        verify(responseConverter).convert(upstreamResponse);
        verify(nativeAdapter, never()).invoke(any());
    }

    @Test
    void preservesNonSuccessOpenAiResponseForExistingErrorFlow() {
        OpenAiCompatibleAdapter openAiAdapter = mock(OpenAiCompatibleAdapter.class);
        AnthropicToOpenAiChatRequestConverter requestConverter = mock(AnthropicToOpenAiChatRequestConverter.class);
        OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter = mock(OpenAiChatToGeminiRequestConverter.class);
        GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter = mock(GeminiToOpenAiChatResponseConverter.class);
        OpenAiChatToAnthropicResponseConverter responseConverter = mock(OpenAiChatToAnthropicResponseConverter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_OPENAI);
        ObjectNode convertedRequest = new ObjectMapper().createObjectNode();
        RelayHttpResponse upstreamResponse = new RelayHttpResponse(HttpStatus.BAD_GATEWAY, new HttpHeaders(), "{\"error\":{}}", "request-3");
        when(requestConverter.convert(relayContext)).thenReturn(convertedRequest);
        when(openAiAdapter.invoke(relayContext, convertedRequest)).thenReturn(upstreamResponse);
        AnthropicMessagesRelayAdapter adapter = new AnthropicMessagesRelayAdapter(
                mock(AnthropicNativeAdapter.class), mock(VertexClaudeNativeAdapter.class), openAiAdapter,
                mock(GeminiNativeAdapter.class), requestConverter,
                openAiChatToGeminiRequestConverter, geminiToOpenAiChatResponseConverter, responseConverter);

        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(upstreamResponse);
        verify(responseConverter, never()).convert(any());
    }

    @Test
    void convertsGeminiSuccessResponseBackToClaude() {
        AnthropicToOpenAiChatRequestConverter requestConverter = mock(AnthropicToOpenAiChatRequestConverter.class);
        OpenAiChatToGeminiRequestConverter openAiChatToGeminiRequestConverter = mock(OpenAiChatToGeminiRequestConverter.class);
        GeminiNativeAdapter geminiAdapter = mock(GeminiNativeAdapter.class);
        GeminiToOpenAiChatResponseConverter geminiToOpenAiChatResponseConverter = mock(GeminiToOpenAiChatResponseConverter.class);
        OpenAiChatToAnthropicResponseConverter responseConverter = mock(OpenAiChatToAnthropicResponseConverter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_GEMINI);
        ObjectMapper objectMapper = new ObjectMapper();
        ObjectNode openAiRequest = objectMapper.createObjectNode();
        ObjectNode geminiRequest = objectMapper.createObjectNode();
        RelayHttpResponse geminiResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(),
                "{\"candidates\":[]}", "request-4");
        RelayHttpResponse openAiResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(),
                "{\"choices\":[]}", null, "{\"usageMetadata\":{}}", "request-4");
        RelayHttpResponse claudeResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(),
                "{\"type\":\"message\"}", "request-4");
        when(requestConverter.convert(relayContext)).thenReturn(openAiRequest);
        when(openAiChatToGeminiRequestConverter.convert(relayContext, openAiRequest)).thenReturn(geminiRequest);
        when(geminiAdapter.invokeGenerateContent(relayContext, geminiRequest)).thenReturn(geminiResponse);
        when(geminiToOpenAiChatResponseConverter.convert(relayContext, geminiResponse)).thenReturn(openAiResponse);
        when(responseConverter.convert(openAiResponse)).thenReturn(claudeResponse);
        AnthropicMessagesRelayAdapter adapter = new AnthropicMessagesRelayAdapter(
                mock(AnthropicNativeAdapter.class), mock(VertexClaudeNativeAdapter.class), mock(OpenAiCompatibleAdapter.class),
                geminiAdapter, requestConverter,
                openAiChatToGeminiRequestConverter, geminiToOpenAiChatResponseConverter, responseConverter);

        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(claudeResponse);
        verify(geminiAdapter).invokeGenerateContent(relayContext, geminiRequest);
        verify(geminiToOpenAiChatResponseConverter).convert(relayContext, geminiResponse);
        verify(responseConverter).convert(openAiResponse);
    }

    @Test
    void delegatesVertexAiChannelToVertexClaudeAdapter() {
        VertexClaudeNativeAdapter vertexClaudeNativeAdapter = mock(VertexClaudeNativeAdapter.class);
        RelayContext relayContext = relayContext(ChannelConstants.TYPE_VERTEX_AI);
        RelayHttpResponse expectedResponse = new RelayHttpResponse(HttpStatus.OK, new HttpHeaders(), "{}", "request-5");
        when(vertexClaudeNativeAdapter.invoke(relayContext)).thenReturn(expectedResponse);
        AnthropicMessagesRelayAdapter adapter = new AnthropicMessagesRelayAdapter(
                mock(AnthropicNativeAdapter.class),
                vertexClaudeNativeAdapter,
                mock(OpenAiCompatibleAdapter.class),
                mock(GeminiNativeAdapter.class),
                mock(AnthropicToOpenAiChatRequestConverter.class),
                mock(OpenAiChatToGeminiRequestConverter.class),
                mock(GeminiToOpenAiChatResponseConverter.class),
                mock(OpenAiChatToAnthropicResponseConverter.class)
        );

        RelayHttpResponse response = adapter.invoke(relayContext);

        assertThat(response).isSameAs(expectedResponse);
        verify(vertexClaudeNativeAdapter).invoke(relayContext);
    }

    private RelayContext relayContext(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setType(channelType);
        RelayContext relayContext = mock(RelayContext.class);
        when(relayContext.getSelectedChannel()).thenReturn(channel);
        return relayContext;
    }
}
