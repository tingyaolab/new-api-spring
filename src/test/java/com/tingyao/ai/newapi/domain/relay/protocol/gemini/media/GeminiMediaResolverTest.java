package com.tingyao.ai.newapi.domain.relay.protocol.gemini.media;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.ByteArrayInputStream;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GeminiMediaResolverTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void downloadsRemoteMediaThroughSsrfProtectedClient() throws Exception {
        SsrfProtectedRemoteContentClient client = mock(SsrfProtectedRemoteContentClient.class);
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(client.get("https://example.com/image.png", Map.of(), Duration.ofSeconds(30)))
                .thenReturn(response);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getContentType()).thenReturn("image/png; charset=binary");
        when(response.getBody()).thenReturn(new ByteArrayInputStream("image".getBytes()));
        ArrayNode parts = objectMapper.createArrayNode();

        new GeminiMediaResolver(client).append("https://example.com/image.png", "", parts);

        assertThat(parts.get(0).path("inlineData").path("mimeType").asText()).isEqualTo("image/png");
        assertThat(parts.get(0).path("inlineData").path("data").asText()).isEqualTo("aW1hZ2U=");
    }
}
