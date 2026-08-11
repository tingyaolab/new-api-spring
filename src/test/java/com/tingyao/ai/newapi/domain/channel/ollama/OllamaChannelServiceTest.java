package com.tingyao.ai.newapi.domain.channel.ollama;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelResult;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.web.dto.channel.OllamaModelOperationRequest;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class OllamaChannelServiceTest {

    private ChannelRepository channelRepository;
    private ChannelKeyCodec channelKeyCodec;
    private ChannelDefaultBaseUrlResolver baseUrlResolver;
    private OllamaChannelRemoteClient remoteClient;
    private OllamaChannelService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        channelKeyCodec = mock(ChannelKeyCodec.class);
        baseUrlResolver = mock(ChannelDefaultBaseUrlResolver.class);
        remoteClient = mock(OllamaChannelRemoteClient.class);
        service = new OllamaChannelService(channelRepository, channelKeyCodec, baseUrlResolver,
                remoteClient, new ObjectMapper());
    }

    @Test
    void pullsModelWithFirstChannelKey() throws Exception {
        ChannelEntity channel = ollamaChannel(7);
        OllamaModelOperationRequest request = request(7, "llama3:8b");
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("first-key\nsecond-key");
        when(baseUrlResolver.resolve("http://ollama.internal", 4)).thenReturn("http://ollama.internal");

        OllamaChannelResult result = service.pullModel(request);

        assertThat(result.isSuccess()).isTrue();
        assertThat(result.getMessageKey()).isEqualTo("channel.ollama_pull_success");
        org.mockito.ArgumentCaptor<com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelTarget> targetCaptor =
                org.mockito.ArgumentCaptor.forClass(com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelTarget.class);
        verify(remoteClient).pullModel(targetCaptor.capture(), org.mockito.ArgumentMatchers.eq("llama3:8b"));
        assertThat(targetCaptor.getValue().getApiKey()).isEqualTo("first-key");
    }

    @Test
    void rejectsNonOllamaChannelBeforeExternalRequest() throws Exception {
        ChannelEntity channel = ollamaChannel(7);
        channel.setType(1);
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));

        OllamaChannelResult result = service.deleteModel(request(7, "llama3:8b"));

        assertThat(result.isSuccess()).isFalse();
        assertThat(result.getMessageKey()).isEqualTo("channel.ollama_unsupported");
        verify(remoteClient, org.mockito.Mockito.never()).deleteModel(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void forwardsTypedProgressAndCompletesAfterSuccessStatus() throws Exception {
        ChannelEntity channel = ollamaChannel(7);
        when(channelRepository.findById(7)).thenReturn(Optional.of(channel));
        when(channelKeyCodec.decode(channel)).thenReturn("key");
        when(baseUrlResolver.resolve("http://ollama.internal", 4)).thenReturn("http://ollama.internal");
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(response.getBody()).thenReturn(new ByteArrayInputStream(("{\"status\":\"downloading\",\"completed\":2,\"total\":10,\"extra\":\"ignored\"}\n"
                + "{\"status\":\"success\",\"completed\":10,\"total\":10}\n")
                .getBytes(StandardCharsets.UTF_8)));
        when(remoteClient.openPullStream(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("llama3:8b")))
                .thenReturn(response);
        List<String> progressEvents = new ArrayList<>();

        OllamaChannelResult result = service.pullModelStream(request(7, "llama3:8b"), progressEvents::add);

        assertThat(result.isSuccess()).isTrue();
        assertThat(progressEvents).containsExactly(
                "{\"status\":\"downloading\",\"total\":10,\"completed\":2}",
                "{\"status\":\"success\",\"total\":10,\"completed\":10}");
        verify(response).close();
    }

    private ChannelEntity ollamaChannel(int id) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(id);
        channel.setType(4);
        channel.setBaseUrl("http://ollama.internal");
        return channel;
    }

    private OllamaModelOperationRequest request(int channelId, String modelName) {
        OllamaModelOperationRequest request = new OllamaModelOperationRequest();
        request.setChannelId(channelId);
        request.setModelName(modelName);
        return request;
    }
}
