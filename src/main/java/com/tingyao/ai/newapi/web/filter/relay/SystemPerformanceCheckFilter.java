package com.tingyao.ai.newapi.web.filter.relay;

import com.tingyao.ai.newapi.domain.perf.management.PerformanceManagementService;
import com.tingyao.ai.newapi.domain.perf.management.model.SystemPerformanceCheckResult;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 在鉴权和模型限流前执行 Go Relay 系统性能断路。 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 15)
public class SystemPerformanceCheckFilter extends OncePerRequestFilter {

    /** 性能断路状态码。 */
    private static final int SERVICE_UNAVAILABLE = HttpServletResponse.SC_SERVICE_UNAVAILABLE;
    /** Go relayV1Router 注册的 POST 路由。 */
    private static final Set<String> RELAY_POST_PATHS = Set.of(
            "/v1/messages",
            "/v1/completions",
            "/v1/chat/completions",
            "/v1/responses",
            "/v1/responses/compact",
            "/v1/edits",
            "/v1/images/generations",
            "/v1/images/edits",
            "/v1/images/variations",
            "/v1/embeddings",
            "/v1/audio/transcriptions",
            "/v1/audio/translations",
            "/v1/audio/speech",
            "/v1/rerank",
            "/v1/moderations",
            "/v1/files",
            "/v1/fine-tunes"
    );

    private final PerformanceManagementService performanceManagementService;
    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;
    private final ClaudeErrorResponseWriter claudeErrorResponseWriter;
    private final I18nService i18nService;

    public SystemPerformanceCheckFilter(PerformanceManagementService performanceManagementService,
                                        OpenAiErrorResponseWriter openAiErrorResponseWriter,
                                        ClaudeErrorResponseWriter claudeErrorResponseWriter,
                                        I18nService i18nService) {
        this.performanceManagementService = performanceManagementService;
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
        this.claudeErrorResponseWriter = claudeErrorResponseWriter;
        this.i18nService = i18nService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isPerformanceProtectedPath(request.getMethod(), request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        SystemPerformanceCheckResult result = performanceManagementService.checkSystemPerformance();
        if (result.isAllowed()) {
            filterChain.doFilter(request, response);
            return;
        }

        String reasonCode = normalizeReasonCode(result.getReasonCode());
        String message = resolveMessage(result, reasonCode);
        if ("/v1/messages".equals(request.getRequestURI())) {
            claudeErrorResponseWriter.writeRelayError(
                    response, SERVICE_UNAVAILABLE, message, "new_api_error");
            return;
        }
        // Go OpenAI 错误结构始终保留空 param 和性能错误 code。
        openAiErrorResponseWriter.writeRelayError(
                response, SERVICE_UNAVAILABLE, message, "new_api_error", reasonCode, "");
    }

    private boolean isPerformanceProtectedPath(String method, String requestUri) {
        if ("POST".equalsIgnoreCase(method)) {
            return RELAY_POST_PATHS.contains(requestUri)
                    || "/pg/chat/completions".equals(requestUri)
                    || requestUri.startsWith("/v1beta/models/")
                    || requestUri.startsWith("/v1/models/")
                    || isEngineEmbeddingPath(requestUri)
                    || isFineTuneActionPath(requestUri);
        }
        if ("GET".equalsIgnoreCase(method)) {
            return isNotImplementedGetPath(requestUri);
        }
        if ("DELETE".equalsIgnoreCase(method)) {
            return isSingleSegmentPath(requestUri, "/v1/files/")
                    || isSingleSegmentPath(requestUri, "/v1/models/");
        }
        return false;
    }

    private boolean isEngineEmbeddingPath(String requestUri) {
        return requestUri.startsWith("/v1/engines/")
                && requestUri.endsWith("/embeddings")
                && isSingleSegmentBetween(requestUri, "/v1/engines/", "/embeddings");
    }

    private boolean isFineTuneActionPath(String requestUri) {
        return requestUri.startsWith("/v1/fine-tunes/")
                && requestUri.endsWith("/cancel")
                && isSingleSegmentBetween(requestUri, "/v1/fine-tunes/", "/cancel");
    }

    private boolean isNotImplementedGetPath(String requestUri) {
        return "/v1/files".equals(requestUri)
                || "/v1/fine-tunes".equals(requestUri)
                || isSingleSegmentPath(requestUri, "/v1/files/")
                || isSingleSegmentBetween(requestUri, "/v1/files/", "/content")
                || isSingleSegmentPath(requestUri, "/v1/fine-tunes/")
                || isSingleSegmentBetween(requestUri, "/v1/fine-tunes/", "/events");
    }

    private boolean isSingleSegmentPath(String requestUri, String prefix) {
        if (!requestUri.startsWith(prefix)) {
            return false;
        }
        String remainder = requestUri.substring(prefix.length());
        return !remainder.isBlank() && !remainder.contains("/");
    }

    private boolean isSingleSegmentBetween(String requestUri, String prefix, String suffix) {
        if (!requestUri.startsWith(prefix) || !requestUri.endsWith(suffix)) {
            return false;
        }
        String remainder = requestUri.substring(prefix.length(), requestUri.length() - suffix.length());
        return !remainder.isBlank() && !remainder.contains("/");
    }

    private String normalizeReasonCode(String reasonCode) {
        return reasonCode == null || reasonCode.isBlank() ? "system_overloaded" : reasonCode;
    }

    private String resolveMessage(SystemPerformanceCheckResult result, String reasonCode) {
        String messageKey = resolveMessageKey(reasonCode);
        if (I18nMessageKeys.PERFORMANCE_SYSTEM_OVERLOADED.equals(messageKey)) {
            return i18nService.translate(messageKey);
        }
        Map<String, Object> templateData = new LinkedHashMap<>();
        templateData.put("Current", String.format(Locale.ROOT, "%.1f", result.getCurrentUsage()));
        templateData.put("Threshold", result.getThreshold());
        return i18nService.translate(messageKey, templateData);
    }

    private String resolveMessageKey(String reasonCode) {
        return switch (reasonCode) {
            case "system_cpu_overloaded" -> I18nMessageKeys.PERFORMANCE_SYSTEM_CPU_OVERLOADED;
            case "system_memory_overloaded" -> I18nMessageKeys.PERFORMANCE_SYSTEM_MEMORY_OVERLOADED;
            case "system_disk_overloaded" -> I18nMessageKeys.PERFORMANCE_SYSTEM_DISK_OVERLOADED;
            default -> I18nMessageKeys.PERFORMANCE_SYSTEM_OVERLOADED;
        };
    }
}
