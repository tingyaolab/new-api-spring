package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.common.context.RequestContext;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.support.util.RequestIdGenerator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component("newApiRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestContextFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Oneapi-Request-Id";
    private static final String MDC_REQUEST_ID_KEY = "requestId";
    private final RequestIdGenerator requestIdGenerator;

    public RequestContextFilter(RequestIdGenerator requestIdGenerator) {
        this.requestIdGenerator = requestIdGenerator;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // Keep Go behavior: always generate a fresh local request id instead of trusting caller-provided values.
        String requestId = requestIdGenerator.generate();

        RequestContext requestContext = new RequestContext(requestId, request.getMethod(), request.getRequestURI());
        RequestContextHolder.set(requestContext);
        MDC.put(MDC_REQUEST_ID_KEY, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(MDC_REQUEST_ID_KEY);
            RequestContextHolder.clear();
        }
    }
}
