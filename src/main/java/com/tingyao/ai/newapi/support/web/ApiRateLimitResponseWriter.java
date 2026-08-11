package com.tingyao.ai.newapi.support.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class ApiRateLimitResponseWriter {

    private final ObjectMapper objectMapper;

    public ApiRateLimitResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void writeTooManyRequests(HttpServletResponse response) throws IOException {
        writeFailure(response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests");
    }

    /** 为路由专属限流器返回与 Go 一致的提示文案。 */
    public void writeTooManyRequests(HttpServletResponse response, String message) throws IOException {
        writeFailure(response, HttpStatus.TOO_MANY_REQUESTS, message);
    }

    public void writeUnauthorized(HttpServletResponse response) throws IOException {
        writeFailure(response, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    private void writeFailure(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiResponse<Void> body = ApiResponse.failure(message, RequestContextHolder.getRequestId());
        objectMapper.writeValue(response.getWriter(), body);
    }
}
