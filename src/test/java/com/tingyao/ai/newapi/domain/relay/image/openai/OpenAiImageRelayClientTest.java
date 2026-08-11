package com.tingyao.ai.newapi.domain.relay.image.openai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.azure.config.AzureChannelProperties;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.PreparedOpenAiImageRequest;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenAiImageRelayClientTest {

    @Test
    void shouldApplyMappingOverridesAuthenticationAndRelayResponse() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<String> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.body()).thenReturn("{\"data\":[{\"url\":\"image\"}]}");
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(
                Map.of("x-request-id", List.of("req-upstream"), "x-ratelimit-limit", List.of("10")),
                (name, value) -> true
        ));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        OpenAiImageRelayClient client = new OpenAiImageRelayClient(
                objectMapper,
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                new AzureChannelProperties(),
                httpClient
        );
        ImageRelayContext context = context(objectMapper);

        PreparedOpenAiImageRequest preparedRequest = client.prepareRequest(context);
        RelayHttpResponse response = client.invoke(context);

        JsonNode preparedBody = objectMapper.readTree(preparedRequest.getBody());
        assertThat(preparedRequest.getUrl()).isEqualTo("https://images.example.com/v1/images/generations");
        assertThat(preparedBody.path("model").asText()).isEqualTo("gpt-image-1-high");
        assertThat(preparedBody.path("quality").asText()).isEqualTo("hd");
        assertThat(preparedRequest.getOverrideHeaders())
                .containsEntry("x-mode", "fast")
                .containsEntry("x-trace", "client-trace");

        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest upstreamRequest = requestCaptor.getValue();
        assertThat(upstreamRequest.uri().toString()).isEqualTo(preparedRequest.getUrl());
        assertThat(upstreamRequest.headers().firstValue("Authorization")).contains("Bearer openai-key");
        assertThat(upstreamRequest.headers().firstValue("OpenAI-Organization")).contains("org-1");
        assertThat(upstreamRequest.headers().firstValue("x-mode")).contains("fast");
        assertThat(upstreamRequest.headers().firstValue("x-trace")).contains("client-trace");
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getUpstreamRequestId()).isEqualTo("req-upstream");
        assertThat(response.getHeaders().getFirst("x-ratelimit-limit")).isEqualTo("10");
    }

    @Test
    void shouldBuildAzureRequestWithQueryVersionAndApiKey() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        HttpClient httpClient = mock(HttpClient.class);
        @SuppressWarnings("unchecked")
        HttpResponse<String> upstreamResponse = mock(HttpResponse.class);
        when(upstreamResponse.statusCode()).thenReturn(200);
        when(upstreamResponse.body()).thenReturn("{\"data\":[{\"url\":\"image\"}]}");
        when(upstreamResponse.headers()).thenReturn(java.net.http.HttpHeaders.of(Map.of(), (name, value) -> true));
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(upstreamResponse);
        OpenAiImageRelayClient client = client(objectMapper, httpClient);
        ImageRelayContext context = azureContext(objectMapper, 1_746_835_200L,
                "/v1/images/generations?api-version=2024-10-21", "2024-06-01");

        PreparedOpenAiImageRequest preparedRequest = client.prepareRequest(context);
        client.invoke(context);

        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://resource.openai.azure.com/openai/deployments/dall.e-3/images/generations"
                        + "?api-version=2024-10-21");
        assertThat(objectMapper.readTree(preparedRequest.getBody()).path("model").asText()).isEqualTo("dall.e-3");
        ArgumentCaptor<HttpRequest> requestCaptor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(requestCaptor.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(requestCaptor.getValue().headers().firstValue("api-key")).contains("azure-key");
        assertThat(requestCaptor.getValue().headers().firstValue("Authorization")).isEmpty();
        assertThat(requestCaptor.getValue().headers().firstValue("OpenAI-Organization")).isEmpty();
    }

    @Test
    void shouldUseChannelVersionAndRemoveDotsForLegacyAzureChannel() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OpenAiImageRelayClient client = client(objectMapper, mock(HttpClient.class));
        ImageRelayContext context = azureContext(
                objectMapper, 1_746_835_199L, IMAGE_PATH, "2024-06-01-preview");

        PreparedOpenAiImageRequest preparedRequest = client.prepareRequest(context);

        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://resource.openai.azure.com/openai/deployments/dalle-3/images/generations"
                        + "?api-version=2024-06-01-preview");
    }

    @Test
    void shouldUseConfiguredDefaultVersionForAzureCloudflareGateway() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        AzureChannelProperties properties = new AzureChannelProperties();
        properties.setDefaultApiVersion("2025-01-01-preview");
        OpenAiImageRelayClient client = new OpenAiImageRelayClient(
                objectMapper,
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                properties,
                mock(HttpClient.class)
        );
        ImageRelayContext context = azureContext(objectMapper, 1_746_835_200L, IMAGE_PATH, null);
        context.getSelectedChannel().setBaseUrl("https://gateway.ai.cloudflare.com/v1/account/gateway/azure");

        PreparedOpenAiImageRequest preparedRequest = client.prepareRequest(context);

        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://gateway.ai.cloudflare.com/v1/account/gateway/azure/dall.e-3/images/generations"
                        + "?api-version=2025-01-01-preview");
    }

    private OpenAiImageRelayClient client(ObjectMapper objectMapper, HttpClient httpClient) {
        return new OpenAiImageRelayClient(
                objectMapper,
                new ParamOverrideEngine(objectMapper),
                new HeaderOverrideEngine(objectMapper),
                new AzureChannelProperties(),
                httpClient
        );
    }

    @Test
    void shouldUseVolcEngineImageGenerationPathWithOpenAiAuthentication() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        OpenAiImageRelayClient client = client(objectMapper, mock(HttpClient.class));
        ImageRelayContext context = context(objectMapper);
        context.getSelectedChannel().setType(ChannelConstants.TYPE_VOLC_ENGINE);
        context.getSelectedChannel().setBaseUrl("https://ark.cn-beijing.volces.com/");

        PreparedOpenAiImageRequest preparedRequest = client.prepareRequest(context);

        assertThat(preparedRequest.getUrl()).isEqualTo(
                "https://ark.cn-beijing.volces.com/api/v3/images/generations");
    }

    private ImageRelayContext azureContext(ObjectMapper objectMapper,
                                           long createdTime,
                                           String requestPath,
                                           String channelApiVersion) throws Exception {
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("dall-e-3");
        request.setPrompt("a cat");
        request.setN(1);
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request,
                objectMapper.readTree("{\"model\":\"dall-e-3\",\"prompt\":\"a cat\"}"),
                new byte[0]
        ).withRequestContext(requestPath, Map.of());
        ChannelEntity channel = new ChannelEntity();
        channel.setId(3);
        channel.setType(ChannelConstants.TYPE_AZURE);
        channel.setBaseUrl("https://resource.openai.azure.com");
        channel.setOpenaiOrganization("ignored-org");
        channel.setOther(channelApiVersion);
        channel.setCreatedTime(createdTime);
        return new ImageRelayContext(
                null, validatedRequest, "default", request.getModel(), "dall.e-3", null, channel, "azure-key"
        );
    }

    private ImageRelayContext context(ObjectMapper objectMapper) throws Exception {
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("gpt-image-1");
        request.setPrompt("a cat");
        request.setN(1);
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request,
                objectMapper.readTree("{\"model\":\"gpt-image-1\",\"prompt\":\"a cat\",\"quality\":\"standard\"}"),
                new byte[0]
        ).withRequestContext(IMAGE_PATH, Map.of("X-Trace", "client-trace"));
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setType(ChannelConstants.TYPE_OPENAI);
        channel.setBaseUrl("https://images.example.com/");
        channel.setOpenaiOrganization("org-1");
        channel.setParamOverride("""
                {
                  "quality":"hd",
                  "operations":[{"mode":"set_header","path":"X-Mode","value":"fast"}]
                }
                """);
        channel.setHeaderOverride("{\"X-Trace\":\"{client_header:X-Trace}\"}");
        return new ImageRelayContext(
                null, validatedRequest, "default", request.getModel(), "gpt-image-1-high", null, channel, "openai-key"
        );
    }

    private static final String IMAGE_PATH = "/v1/images/generations";
}
