package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitService;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ModelRequestRateLimitFilterTest {

    @Test
    void shouldApplyRateLimitToImageGenerationRoute() {
        ExposedModelRequestRateLimitFilter filter = new ExposedModelRequestRateLimitFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/images/generations"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/images/edits"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/edits"))).isTrue();
    }

    @Test
    void shouldApplyRateLimitToEmbeddingsRoute() {
        ExposedModelRequestRateLimitFilter filter = new ExposedModelRequestRateLimitFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/embeddings"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/engines/text-embedding-004/embeddings"))).isTrue();
    }

    @Test
    void shouldApplyRateLimitToAnthropicMessagesRoute() {
        ExposedModelRequestRateLimitFilter filter = new ExposedModelRequestRateLimitFilter();

        assertThat(filter.shouldFilter(request("POST", "/v1/messages"))).isTrue();
    }

    @Test
    void shouldApplyRateLimitToNotImplementedRelayRoutes() {
        ExposedModelRequestRateLimitFilter filter = new ExposedModelRequestRateLimitFilter();

        assertThat(filter.shouldFilter(request("GET", "/v1/files"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/files/file_123/content"))).isTrue();
        assertThat(filter.shouldFilter(request("POST", "/v1/fine-tunes"))).isTrue();
        assertThat(filter.shouldFilter(request("GET", "/v1/fine-tunes/job_123/events"))).isTrue();
        assertThat(filter.shouldFilter(request("DELETE", "/v1/models/gpt-4o"))).isTrue();
    }

    private MockHttpServletRequest request(String method, String path) {
        return new MockHttpServletRequest(method, path);
    }

    private static class ExposedModelRequestRateLimitFilter extends ModelRequestRateLimitFilter {

        private ExposedModelRequestRateLimitFilter() {
            super(mock(ModelRequestRateLimitService.class), mock(OpenAiErrorResponseWriter.class));
        }

        private boolean shouldFilter(HttpServletRequest request) {
            return !shouldNotFilter(request);
        }
    }
}
