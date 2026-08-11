package com.tingyao.ai.newapi.web.filter;

import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.TaskContentAuthenticationService;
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
@Order(Ordered.HIGHEST_PRECEDENCE + 21)
public class TaskContentAuthFilter extends OncePerRequestFilter {

    public static final String USER_ID_ATTRIBUTE = TaskContentAuthFilter.class.getName() + ".userId";

    private final TaskContentAuthenticationService taskContentAuthenticationService;
    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;

    public TaskContentAuthFilter(TaskContentAuthenticationService taskContentAuthenticationService,
                                 OpenAiErrorResponseWriter openAiErrorResponseWriter) {
        this.taskContentAuthenticationService = taskContentAuthenticationService;
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isTaskContentPath(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            Integer userId = taskContentAuthenticationService.authenticate(request);
            request.setAttribute(USER_ID_ATTRIBUTE, userId);
            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            openAiErrorResponseWriter.writeForException(response, exception);
        } finally {
            request.removeAttribute(USER_ID_ATTRIBUTE);
        }
    }

    private boolean isTaskContentPath(HttpServletRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return false;
        }
        String requestUri = request.getRequestURI();
        String prefix = "/v1/videos/";
        String suffix = "/content";
        if (!requestUri.startsWith(prefix) || !requestUri.endsWith(suffix)) {
            return false;
        }
        String taskId = requestUri.substring(prefix.length(), requestUri.length() - suffix.length());
        return !taskId.isBlank() && !taskId.contains("/");
    }
}
