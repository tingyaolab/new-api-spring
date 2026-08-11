package com.tingyao.ai.newapi.domain.relay.protocol.gemini;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.support.web.StoredRequestBody;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiNativeRequestParserTest {

    private final GeminiNativeRequestParser parser = new GeminiNativeRequestParser(new ObjectMapper());

    @Test
    void parseBuildsRelayRequestForGenerateContent() {
        StoredRequestBody body = new StoredRequestBody(("{"
                + "\"contents\":[{\"parts\":[{\"text\":\"hello\"}]}],"
                + "\"generationConfig\":{\"maxOutputTokens\":128}"
                + "}").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1beta/models/gemini-2.0-flash:generateContent");

        GeminiNativeRequest geminiRequest = parser.parse("gemini-2.0-flash:generateContent", body, request);

        assertThat(geminiRequest.getModel()).isEqualTo("gemini-2.0-flash");
        assertThat(geminiRequest.getAction()).isEqualTo("generateContent");
        assertThat(geminiRequest.isStream()).isFalse();
        assertThat(geminiRequest.getRelayRequest().getRequest().getModel()).isEqualTo("gemini-2.0-flash");
        assertThat(geminiRequest.getRelayRequest().getRequest().getMaxTokens()).isEqualTo(128);
        assertThat(geminiRequest.getRelayRequest().getRequest().getMessages()).hasSize(1);
    }

    @Test
    void parseDetectsStreamByAltSse() {
        StoredRequestBody body = new StoredRequestBody("{\"contents\":[{\"parts\":[{\"text\":\"hello\"}]}]}"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1beta/models/gemini-2.0-flash:generateContent");
        request.setParameter("alt", "sse");

        GeminiNativeRequest geminiRequest = parser.parse("gemini-2.0-flash:generateContent", body, request);

        assertThat(geminiRequest.isStream()).isTrue();
    }

    @Test
    void parseDetectsStreamByStreamGenerateContentAction() {
        StoredRequestBody body = new StoredRequestBody("{\"contents\":[{\"parts\":[{\"text\":\"hello\"}]}]}"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1beta/models/gemini-2.0-flash:streamGenerateContent");

        GeminiNativeRequest geminiRequest = parser.parse("gemini-2.0-flash:streamGenerateContent", body, request);

        assertThat(geminiRequest.getAction()).isEqualTo("streamGenerateContent");
        assertThat(geminiRequest.isStream()).isTrue();
    }

    @Test
    void parseRejectsMissingContents() {
        StoredRequestBody body = new StoredRequestBody("{}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1beta/models/gemini-2.0-flash:generateContent");

        assertThatThrownBy(() -> parser.parse("gemini-2.0-flash:generateContent", body, request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Gemini contents is required");
    }
}
