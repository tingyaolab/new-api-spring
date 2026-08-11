package com.tingyao.ai.newapi.support.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class OpenAiErrorResponseWriter {

    private final ObjectMapper objectMapper;
    private final I18nService i18nService;

    public OpenAiErrorResponseWriter(ObjectMapper objectMapper) {
        this(objectMapper, null);
    }

    @Autowired
    public OpenAiErrorResponseWriter(ObjectMapper objectMapper, I18nService i18nService) {
        this.objectMapper = objectMapper;
        this.i18nService = i18nService;
    }

    public void writeUnauthorized(HttpServletResponse response, String message) throws IOException {
        writeError(response, HttpServletResponse.SC_UNAUTHORIZED, message, "new_api_error");
    }

    public void writeUpstreamError(HttpServletResponse response, String message) throws IOException {
        writeError(response, HttpServletResponse.SC_OK, message, "upstream_error");
    }

    public void writeRelayError(HttpServletResponse response,
                                int status,
                                String message,
                                String type) throws IOException {
        writeError(response, status, message, type, null);
    }

    public void writeRelayError(HttpServletResponse response,
                                int status,
                                String message,
                                String type,
                                String code) throws IOException {
        writeError(response, status, message, type, code);
    }

    /** 写出包含 Go 兼容 param 字段的 Relay 错误。 */
    public void writeRelayError(HttpServletResponse response,
                                int status,
                                String message,
                                String type,
                                String code,
                                String param) throws IOException {
        writeError(response, status, message, type, code, param);
    }

    /** 输出 Go RelayNotImplemented 固定使用的 OpenAI 兼容错误体。 */
    public void writeRelayNotImplemented(HttpServletResponse response) throws IOException {
        writeError(response, HttpServletResponse.SC_NOT_IMPLEMENTED,
                "API not implemented", "new_api_error", "api_not_implemented", "");
    }

    public void writeForException(HttpServletResponse response, Exception exception) throws IOException {
        if (exception instanceof BusinessException businessException) {
            writeError(response, businessException.getResponseStatusCode(),
                    resolveMessage(businessException), "new_api_error");
            return;
        }
        writeUpstreamError(response, exception.getMessage());
    }

    private String resolveMessage(BusinessException exception) {
        if (exception instanceof I18nBusinessException i18nException && i18nService != null) {
            return i18nService.translate(i18nException.getMessageKey(), i18nException.getTemplateData());
        }
        return exception.getMessage();
    }

    private void writeError(HttpServletResponse response,
                            int status,
                            String message,
                            String type) throws IOException {
        writeError(response, status, message, type, null);
    }

    private void writeError(HttpServletResponse response,
                            int status,
                            String message,
                            String type,
                            String code) throws IOException {
        writeError(response, status, message, type, code, null);
    }

    private void writeError(HttpServletResponse response,
                            int status,
                            String message,
                            String type,
                            String code,
                            String param) throws IOException {
        if (response.isCommitted()) {
            return;
        }

        response.resetBuffer();
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json;charset=UTF-8");

        Map<String, Object> errorBody = new LinkedHashMap<>();
        errorBody.put("message", message);
        errorBody.put("type", type);
        if (param != null) {
            errorBody.put("param", param);
        }
        if (code != null && !code.isBlank()) {
            errorBody.put("code", code);
        }

        Map<String, Object> responseBody = new LinkedHashMap<>();
        responseBody.put("error", errorBody);

        objectMapper.writeValue(response.getWriter(), responseBody);
    }
}
