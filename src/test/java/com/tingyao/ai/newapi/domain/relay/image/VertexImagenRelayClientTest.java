package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiUrlBuilder;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VertexImagenRelayClientTest {

    @Test
    void shouldUsePredictAndMapUnfilteredImagesToOpenAiResponse() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<String> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.body()).thenReturn("""
                {"predictions":[
                  {"bytesBase64Encoded":"kept-image"},
                  {"raiFilteredReason":"SAFETY"}
                ]}
                """);
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of(), (name, value) -> true));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(upstreamResponse);

        VertexAiSettingsResolver settingsResolver = new VertexAiSettingsResolver(objectMapper);
        VertexImagenRelayClient client = new VertexImagenRelayClient(
                objectMapper,
                mock(VertexAiAccessTokenService.class),
                settingsResolver,
                new VertexAiUrlBuilder(settingsResolver),
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                httpClient,
                Clock.fixed(Instant.ofEpochSecond(1_700_000_000L), ZoneOffset.UTC)
        );

        RelayHttpResponse response = client.invoke(imageRelayContext(objectMapper));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getBody()).isEqualTo("{\"created\":1700000000,\"data\":[{\"b64_json\":\"kept-image\"}]}");
        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requestCaptor.getValue().uri().toString()).isEqualTo(
                "https://us-central1-aiplatform.googleapis.com/v1"
                        + "/publishers/google/models/imagen-3.0-generate-002:predict?key=vertex-key"
        );
    }

    private ImageRelayContext imageRelayContext(ObjectMapper objectMapper) throws Exception {
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("imagen-3.0-generate-002");
        request.setPrompt("a cat");
        request.setN(2);
        request.setSize("1536x1024");
        request.setQuality("hd");
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request,
                objectMapper.readTree("{\"model\":\"imagen-3.0-generate-002\"}"),
                new byte[0]
        ).withRequestContext("/v1/images/generations", Map.of());
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(10);
        channelEntity.setType(ChannelConstants.TYPE_VERTEX_AI);
        channelEntity.setBaseUrl("");
        channelEntity.setSettings("{\"vertex_key_type\":\"api_key\"}");
        channelEntity.setOther("us-central1");
        return new ImageRelayContext(
                null, validatedRequest, "default", request.getModel(), request.getModel(), null, channelEntity, "vertex-key"
        );
    }
}
