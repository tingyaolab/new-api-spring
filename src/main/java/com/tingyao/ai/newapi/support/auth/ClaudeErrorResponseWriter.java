package com.tingyao.ai.newapi.support.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 写出 Anthropic Messages 协议的错误响应。 */
@Component
public class ClaudeErrorResponseWriter {

    private final ObjectMapper objectMapper;

    public ClaudeErrorResponseWriter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void writeRelayError(HttpServletResponse response,
                                int status,
                                String message,
                                String type) throws IOException {
        if (response.isCommitted()) {
            return;
        }

        response.resetBuffer();
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");

        // Go RelayFormatClaude 使用根 type 与内层 error 的双层结构。
        Map<String, Object> errorBody = new LinkedHashMap<>();
        errorBody.put("type", type);
        errorBody.put("message", message);

        Map<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("type", "error");
        responseBody.put("error", errorBody);
        objectMapper.writeValue(response.getWriter(), responseBody);
    }
}
