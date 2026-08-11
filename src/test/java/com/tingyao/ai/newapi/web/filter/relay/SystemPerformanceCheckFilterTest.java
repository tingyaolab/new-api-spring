package com.tingyao.ai.newapi.web.filter.relay;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.perf.management.PerformanceManagementService;
import com.tingyao.ai.newapi.domain.perf.management.model.SystemPerformanceCheckResult;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.filter.ModelRequestRateLimitFilter;
import com.tingyao.ai.newapi.web.filter.TokenAuthFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemPerformanceCheckFilterTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final PerformanceManagementService performanceService = mock(PerformanceManagementService.class);
    private final I18nService i18nService = mock(I18nService.class);
    private final TestableSystemPerformanceCheckFilter filter = new TestableSystemPerformanceCheckFilter(
            performanceService,
            new OpenAiErrorResponseWriter(objectMapper),
            new ClaudeErrorResponseWriter(objectMapper),
            i18nService
    );

    @ParameterizedTest
    @MethodSource("protectedRelayRequests")
    void protectsGoRelayRoutes(String method, String requestUri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, requestUri);

        assertThat(filter.shouldFilter(request)).isTrue();
    }

    @ParameterizedTest
    @MethodSource("excludedRequests")
    void excludesModelCatalogWebSocketAndNonRelayRoutes(String method, String requestUri) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, requestUri);

        assertThat(filter.shouldFilter(request)).isFalse();
    }

    @Test
    void allowsRequestWhenPerformanceIsWithinThreshold() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        when(performanceService.checkSystemPerformance()).thenReturn(SystemPerformanceCheckResult.allowed());

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
    }

    @ParameterizedTest
    @MethodSource("performanceFailures")
    void writesOpenAiErrorForEveryPerformanceThreshold(String reasonCode, String messageKey) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        when(performanceService.checkSystemPerformance())
                .thenReturn(SystemPerformanceCheckResult.rejected(reasonCode, 91.6D, 90));
        when(i18nService.translate(eq(messageKey), anyMap())).thenReturn("translated overload");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        JsonNode responseBody = objectMapper.readTree(response.getContentAsByteArray());
        assertThat(responseBody.path("error").path("message").asText()).isEqualTo("translated overload");
        assertThat(responseBody.path("error").path("type").asText()).isEqualTo("new_api_error");
        assertThat(responseBody.path("error").path("param").asText()).isEmpty();
        assertThat(responseBody.path("error").path("code").asText()).isEqualTo(reasonCode);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> templateCaptor = ArgumentCaptor.forClass(Map.class);
        verify(i18nService).translate(eq(messageKey), templateCaptor.capture());
        assertThat(templateCaptor.getValue())
                .containsEntry("Current", "91.6")
                .containsEntry("Threshold", 90);
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void writesClaudeErrorForMessagesBeforeAuthentication() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/messages");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        when(performanceService.checkSystemPerformance()).thenReturn(
                SystemPerformanceCheckResult.rejected("system_memory_overloaded", 92.0D, 90));
        when(i18nService.translate(eq(I18nMessageKeys.PERFORMANCE_SYSTEM_MEMORY_OVERLOADED), anyMap()))
                .thenReturn("translated memory overload");

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        JsonNode responseBody = objectMapper.readTree(response.getContentAsByteArray());
        assertThat(responseBody.path("type").asText()).isEqualTo("error");
        assertThat(responseBody.path("error").path("type").asText()).isEqualTo("new_api_error");
        assertThat(responseBody.path("error").path("message").asText())
                .isEqualTo("translated memory overload");
        verify(chain, never()).doFilter(request, response);
    }

    @Test
    void runsBeforeTokenAuthenticationFilter() {
        Order performanceOrder = SystemPerformanceCheckFilter.class.getAnnotation(Order.class);
        Order tokenAuthOrder = TokenAuthFilter.class.getAnnotation(Order.class);
        Order modelRateLimitOrder = ModelRequestRateLimitFilter.class.getAnnotation(Order.class);

        assertThat(performanceOrder).isNotNull();
        assertThat(tokenAuthOrder).isNotNull();
        assertThat(modelRateLimitOrder).isNotNull();
        assertThat(performanceOrder.value()).isEqualTo(Ordered.HIGHEST_PRECEDENCE + 15);
        assertThat(performanceOrder.value()).isLessThan(tokenAuthOrder.value());
        assertThat(performanceOrder.value()).isLessThan(modelRateLimitOrder.value());
    }

    private static Stream<Arguments> protectedRelayRequests() {
        return Stream.of(
                Arguments.of("POST", "/pg/chat/completions"),
                Arguments.of("POST", "/v1/messages"),
                Arguments.of("POST", "/v1/completions"),
                Arguments.of("POST", "/v1/chat/completions"),
                Arguments.of("POST", "/v1/responses"),
                Arguments.of("POST", "/v1/responses/compact"),
                Arguments.of("POST", "/v1/edits"),
                Arguments.of("POST", "/v1/images/generations"),
                Arguments.of("POST", "/v1/images/edits"),
                Arguments.of("POST", "/v1/images/variations"),
                Arguments.of("POST", "/v1/embeddings"),
                Arguments.of("POST", "/v1/audio/transcriptions"),
                Arguments.of("POST", "/v1/audio/translations"),
                Arguments.of("POST", "/v1/audio/speech"),
                Arguments.of("POST", "/v1/rerank"),
                Arguments.of("POST", "/v1/moderations"),
                Arguments.of("POST", "/v1/engines/gemini/embeddings"),
                Arguments.of("POST", "/v1/models/gemini:generateContent"),
                Arguments.of("POST", "/v1beta/models/gemini:generateContent"),
                Arguments.of("GET", "/v1/files"),
                Arguments.of("POST", "/v1/files"),
                Arguments.of("GET", "/v1/files/file-1"),
                Arguments.of("DELETE", "/v1/files/file-1"),
                Arguments.of("GET", "/v1/files/file-1/content"),
                Arguments.of("GET", "/v1/fine-tunes"),
                Arguments.of("POST", "/v1/fine-tunes"),
                Arguments.of("GET", "/v1/fine-tunes/job-1"),
                Arguments.of("POST", "/v1/fine-tunes/job-1/cancel"),
                Arguments.of("GET", "/v1/fine-tunes/job-1/events"),
                Arguments.of("DELETE", "/v1/models/model-1")
        );
    }

    private static Stream<Arguments> excludedRequests() {
        return Stream.of(
                Arguments.of("GET", "/v1/models"),
                Arguments.of("GET", "/v1/models/gpt-4o"),
                Arguments.of("GET", "/v1beta/models"),
                Arguments.of("GET", "/v1beta/openai/models"),
                Arguments.of("GET", "/v1/realtime"),
                Arguments.of("POST", "/v1/videos"),
                Arguments.of("GET", "/api/status"),
                Arguments.of("PUT", "/v1/files"),
                Arguments.of("POST", "/v1/engines/a/b/embeddings"),
                Arguments.of("GET", "/v1/files/a/b")
        );
    }

    private static Stream<Arguments> performanceFailures() {
        return Stream.of(
                Arguments.of("system_cpu_overloaded", I18nMessageKeys.PERFORMANCE_SYSTEM_CPU_OVERLOADED),
                Arguments.of("system_memory_overloaded", I18nMessageKeys.PERFORMANCE_SYSTEM_MEMORY_OVERLOADED),
                Arguments.of("system_disk_overloaded", I18nMessageKeys.PERFORMANCE_SYSTEM_DISK_OVERLOADED)
        );
    }

    private static class TestableSystemPerformanceCheckFilter extends SystemPerformanceCheckFilter {

        TestableSystemPerformanceCheckFilter(PerformanceManagementService performanceManagementService,
                                             OpenAiErrorResponseWriter openAiErrorResponseWriter,
                                             ClaudeErrorResponseWriter claudeErrorResponseWriter,
                                             I18nService i18nService) {
            super(performanceManagementService, openAiErrorResponseWriter, claudeErrorResponseWriter, i18nService);
        }

        boolean shouldFilter(HttpServletRequest request) {
            return !super.shouldNotFilter(request);
        }
    }
}
