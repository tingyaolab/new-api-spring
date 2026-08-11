package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitDecision;
import com.tingyao.ai.newapi.domain.ratelimit.ModelRequestRateLimitService;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class ModelRequestRateLimitFilter extends OncePerRequestFilter {

    private static final int HTTP_STATUS_TOO_MANY_REQUESTS = 429;

    private final ModelRequestRateLimitService modelRequestRateLimitService;
    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;

    public ModelRequestRateLimitFilter(ModelRequestRateLimitService modelRequestRateLimitService,
                                       OpenAiErrorResponseWriter openAiErrorResponseWriter) {
        this.modelRequestRateLimitService = modelRequestRateLimitService;
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isRelayGenerationPath(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            filterChain.doFilter(request, response);
            return;
        }

        ModelRequestRateLimitDecision decision = modelRequestRateLimitService.checkBeforeRequest(tokenContext);
        if (!decision.isAllowed()) {
            openAiErrorResponseWriter.writeRelayError(response, HTTP_STATUS_TOO_MANY_REQUESTS,
                    decision.getMessage(), "new_api_error");
            return;
        }

        filterChain.doFilter(request, response);
        if (response.getStatus() < HttpServletResponse.SC_BAD_REQUEST) {
            modelRequestRateLimitService.recordSuccessfulRequest(tokenContext);
        }
    }

    private boolean isRelayGenerationPath(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        if (isNotImplementedRelayPath(request.getMethod(), requestUri)) {
            return true;
        }
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        return "/v1/chat/completions".equals(requestUri)
                || "/v1/completions".equals(requestUri)
                || "/v1/embeddings".equals(requestUri)
                || "/v1/responses".equals(requestUri)
                || "/v1/responses/compact".equals(requestUri)
                || "/v1/rerank".equals(requestUri)
                || "/v1/moderations".equals(requestUri)
                || "/v1/messages".equals(requestUri)
                || "/v1/images/generations".equals(requestUri)
                || "/v1/images/edits".equals(requestUri)
                || "/v1/edits".equals(requestUri)
                || requestUri.startsWith("/v1/audio/")
                || requestUri.startsWith("/v1beta/models/")
                || requestUri.startsWith("/v1/models/")
                || requestUri.startsWith("/v1/engines/");
    }

    /** Go 的 relayV1Router 对文件、微调等占位路由同样执行模型请求限流。 */
    private boolean isNotImplementedRelayPath(String method, String requestUri) {
        return "/v1/images/variations".equals(requestUri)
                || "/v1/files".equals(requestUri)
                || requestUri.startsWith("/v1/files/")
                || "/v1/fine-tunes".equals(requestUri)
                || requestUri.startsWith("/v1/fine-tunes/")
                || ("DELETE".equalsIgnoreCase(method) && requestUri.startsWith("/v1/models/"));
    }
}
