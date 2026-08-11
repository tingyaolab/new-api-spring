package com.tingyao.ai.newapi.web.advice;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.auth.OpenAiErrorResponseWriter;
import com.tingyao.ai.newapi.support.auth.ClaudeErrorResponseWriter;
import com.tingyao.ai.newapi.support.util.ClientAbortDetector;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.web.controller.billing.BillingController;
import com.tingyao.ai.newapi.web.controller.model.RelayModelController;
import com.tingyao.ai.newapi.web.controller.relay.GeminiNativeController;
import com.tingyao.ai.newapi.web.controller.relay.AnthropicMessagesController;
import com.tingyao.ai.newapi.web.controller.relay.PlaygroundRelayController;
import com.tingyao.ai.newapi.web.controller.relay.RelayController;
import com.tingyao.ai.newapi.web.controller.task.TaskContentProxyController;
import com.tingyao.ai.newapi.web.controller.task.TaskRelayController;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.io.IOException;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = {BillingController.class, RelayController.class, PlaygroundRelayController.class, GeminiNativeController.class, AnthropicMessagesController.class, RelayModelController.class, TaskRelayController.class, TaskContentProxyController.class})
public class OpenAiCompatibleExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleExceptionHandler.class);

    private final OpenAiErrorResponseWriter openAiErrorResponseWriter;
    private final ClaudeErrorResponseWriter claudeErrorResponseWriter;
    private final I18nService i18nService;

    @Autowired
    public OpenAiCompatibleExceptionHandler(OpenAiErrorResponseWriter openAiErrorResponseWriter,
                                            ClaudeErrorResponseWriter claudeErrorResponseWriter,
                                            I18nService i18nService) {
        this.openAiErrorResponseWriter = openAiErrorResponseWriter;
        this.claudeErrorResponseWriter = claudeErrorResponseWriter;
        this.i18nService = i18nService;
    }

    /** 兼容既有独立 MVC 测试中的手工构造。 */
    public OpenAiCompatibleExceptionHandler(OpenAiErrorResponseWriter openAiErrorResponseWriter,
                                            ClaudeErrorResponseWriter claudeErrorResponseWriter) {
        this(openAiErrorResponseWriter, claudeErrorResponseWriter, null);
    }

    @ExceptionHandler(BusinessException.class)
    public void handleBusiness(HttpServletRequest request,
                               HttpServletResponse response,
                               BusinessException exception) throws IOException {
        String message = resolveMessage(exception);
        // Relay 入口使用独立的 OpenAI 错误响应，因此在此集中保留完整异常上下文。
        log.error("OpenAI-compatible business request failed, path={}, method={}, errorCode={}, message={}",
                request.getRequestURI(),
                request.getMethod(),
                exception.getErrorCode().getCode(),
                exception.getMessage(),
                exception);

        // Billing compatibility endpoints follow the legacy OpenAI-style 200 error body behavior.
        if (isBillingPath(request.getRequestURI()) && exception.getErrorCode() != ErrorCode.UNAUTHORIZED) {
            openAiErrorResponseWriter.writeUpstreamError(response, message);
            return;
        }
        if (isAnthropicMessagesPath(request.getRequestURI())) {
            // /v1/messages 的业务异常必须保持 Claude 协议，认证过滤器仍遵循 Go 的 OpenAI 兼容错误体。
            claudeErrorResponseWriter.writeRelayError(response, exception.getResponseStatusCode(),
                    message, "new_api_error");
            return;
        }

        openAiErrorResponseWriter.writeRelayError(response, exception.getResponseStatusCode(), message,
                resolveErrorType(request.getRequestURI(), exception), resolveErrorCode(request.getRequestURI(), exception));
    }

    @ExceptionHandler(Exception.class)
    public void handleUnexpected(HttpServletRequest request,
                                 HttpServletResponse response,
                                 Exception exception) throws IOException {
        if (ClientAbortDetector.isClientAbort(exception)) {
            log.warn("OpenAI-compatible client disconnected, path={}, reason={}",
                    request.getRequestURI(),
                    ClientAbortDetector.resolveAbortReason(exception));
            return;
        }
        log.error("OpenAI-compatible endpoint failed, path={}", request.getRequestURI(), exception);
        if (isBillingPath(request.getRequestURI())) {
            openAiErrorResponseWriter.writeUpstreamError(response, "Internal server error");
            return;
        }
        if (isAnthropicMessagesPath(request.getRequestURI())) {
            claudeErrorResponseWriter.writeRelayError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Internal server error", "new_api_error");
            return;
        }
        openAiErrorResponseWriter.writeRelayError(
                response,
                HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                "Internal server error",
                "new_api_error"
        );
    }

    private boolean isBillingPath(String requestUri) {
        return requestUri.startsWith("/dashboard/billing/")
                || requestUri.startsWith("/v1/dashboard/billing/");
    }

    private String resolveMessage(BusinessException exception) {
        if (exception instanceof I18nBusinessException i18nException && i18nService != null) {
            return i18nService.translate(i18nException.getMessageKey(), i18nException.getTemplateData());
        }
        return exception.getMessage();
    }

    private boolean isAnthropicMessagesPath(String requestUri) {
        return "/v1/messages".equals(requestUri);
    }

    private String resolveErrorType(String requestUri, BusinessException exception) {
        if (requestUri.startsWith("/v1/videos/") && requestUri.endsWith("/content")
                && (exception.getErrorCode() == ErrorCode.INVALID_ARGUMENT
                || exception.getErrorCode() == ErrorCode.NOT_FOUND)) {
            return "invalid_request_error";
        }
        return "new_api_error";
    }

    private String resolveErrorCode(String requestUri, BusinessException exception) {
        if ("/pg/chat/completions".equals(requestUri)
                && exception.getErrorCode() == ErrorCode.FORBIDDEN
                && "暂不支持使用 access token".equals(exception.getMessage())) {
            return "access_denied";
        }
        return null;
    }
}
