package com.tingyao.ai.newapi.domain.token.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class WebSocketTokenExtractorTest {

    private final TokenAuthService tokenAuthService = mock(TokenAuthService.class);
    private final WebSocketTokenExtractor extractor = new WebSocketTokenExtractor(tokenAuthService);

    @Test
    void shouldExtractOpenAiCompatibleProtocolToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Sec-WebSocket-Protocol",
                "realtime, openai-insecure-api-key.sk-example, openai-beta.realtime-v1");

        assertThat(extractor.extract(request)).contains("sk-example");
        assertThat(extractor.usesProtocolAuthentication(request)).isTrue();
    }

    @Test
    void shouldRejectProtocolHeaderWithoutApiKeyPrefix() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Sec-WebSocket-Protocol", "realtime, openai-beta.realtime-v1");

        assertThat(extractor.extract(request)).isEmpty();
        assertThat(extractor.usesProtocolAuthentication(request)).isFalse();
    }

    @Test
    void shouldPreferProtocolTokenWhenBearerIsAlsoPresent() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Sec-WebSocket-Protocol",
                "realtime, openai-insecure-api-key.protocol-key, openai-beta.realtime-v1");
        when(tokenAuthService.extractToken(request)).thenReturn(java.util.Optional.of("header-key"));

        assertThat(extractor.extract(request)).contains("protocol-key");
    }
}
