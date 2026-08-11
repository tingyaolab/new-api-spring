package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.token.auth.TokenAuthService;
import com.tingyao.ai.newapi.domain.token.auth.TokenContextFactory;
import com.tingyao.ai.newapi.domain.token.auth.ValidatedToken;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.springframework.core.annotation.Order;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class TokenAuthFilter extends OncePerRequestFilter {

    private final TokenAuthService tokenAuthService;
    private final TokenContextFactory tokenContextFactory;
    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;
    private final ClientIpResolver clientIpResolver;

    public TokenAuthFilter(TokenAuthService tokenAuthService,
                           TokenContextFactory tokenContextFactory,
                           OpenAiErrorResponseWriter openAiErrorResponseWriter,
                           ClientIpResolver clientIpResolver) {
        this.tokenAuthService = tokenAuthService;
        this.tokenContextFactory = tokenContextFactory;
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
        this.clientIpResolver = clientIpResolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isProtectedTokenPath(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            ValidatedToken validatedToken = tokenAuthService.validate(
                    tokenAuthService.extractToken(request).orElse(null),
                    false,
                    clientIpResolver.resolve(request)
            );
            // Relay and OpenAI-compatible billing share the same token context contract.
            TokenContextHolder.set(tokenContextFactory.create(validatedToken));
            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            openAiErrorResponseWriter.writeForException(response, exception);
        } finally {
            TokenContextHolder.clear();
        }
    }

    private boolean isProtectedTokenPath(HttpServletRequest request) {
        String requestUri = request.getRequestURI();
        if ("/v1/audio/transcriptions/realtime".equals(requestUri)) {
            return false;
        }
        return "/dashboard/billing/subscription".equals(requestUri)
                || "/dashboard/billing/usage".equals(requestUri)
                || "/v1/dashboard/billing/subscription".equals(requestUri)
                || "/v1/dashboard/billing/usage".equals(requestUri)
                || "/v1/models".equals(requestUri)
                || requestUri.startsWith("/v1/models/")
                || requestUri.startsWith("/v1/engines/")
                || "/v1beta/models".equals(requestUri)
                || requestUri.startsWith("/v1beta/models/")
                || "/v1beta/openai/models".equals(requestUri)
                || "/v1/messages".equals(requestUri)
                || "/v1/chat/completions".equals(requestUri)
                || "/v1/completions".equals(requestUri)
                || "/v1/embeddings".equals(requestUri)
                || "/v1/responses".equals(requestUri)
                || "/v1/responses/compact".equals(requestUri)
                || "/v1/rerank".equals(requestUri)
                || "/v1/moderations".equals(requestUri)
                || "/v1/images/generations".equals(requestUri)
                || "/v1/images/edits".equals(requestUri)
                || "/v1/edits".equals(requestUri)
                || requestUri.startsWith("/v1/audio/")
                || isNotImplementedRelayPath(requestUri)
                || isTaskRelayPath(request.getMethod(), requestUri);
    }

    /** 与 Go relayV1Router 一致，未实现路由也必须先完成 TokenAuth。 */
    private boolean isNotImplementedRelayPath(String requestUri) {
        return "/v1/images/variations".equals(requestUri)
                || "/v1/files".equals(requestUri)
                || requestUri.startsWith("/v1/files/")
                || "/v1/fine-tunes".equals(requestUri)
                || requestUri.startsWith("/v1/fine-tunes/")
                || requestUri.startsWith("/v1/models/");
    }

    private boolean isTaskRelayPath(String method, String requestUri) {
        if ("POST".equalsIgnoreCase(method)) {
            return "/v1/videos".equals(requestUri)
                    || "/v1/video/generations".equals(requestUri)
                    || isOpenAiVideoRemixPath(requestUri);
        }
        if ("GET".equalsIgnoreCase(method)) {
            return isOpenAiVideoFetchPath(requestUri) || isGenericVideoFetchPath(requestUri);
        }
        return false;
    }

    private boolean isOpenAiVideoRemixPath(String requestUri) {
        return requestUri.startsWith("/v1/videos/")
                && requestUri.endsWith("/remix")
                && hasSinglePathSegmentBetween(requestUri, "/v1/videos/", "/remix");
    }

    private boolean isOpenAiVideoFetchPath(String requestUri) {
        return requestUri.startsWith("/v1/videos/")
                && hasSinglePathSegmentAfter(requestUri, "/v1/videos/");
    }

    private boolean isGenericVideoFetchPath(String requestUri) {
        return requestUri.startsWith("/v1/video/generations/")
                && hasSinglePathSegmentAfter(requestUri, "/v1/video/generations/");
    }

    private boolean hasSinglePathSegmentAfter(String requestUri, String prefix) {
        String remainder = requestUri.substring(prefix.length());
        return !remainder.isBlank() && !remainder.contains("/");
    }

    private boolean hasSinglePathSegmentBetween(String requestUri, String prefix, String suffix) {
        String remainder = requestUri.substring(prefix.length(), requestUri.length() - suffix.length());
        return !remainder.isBlank() && !remainder.contains("/");
    }
}
