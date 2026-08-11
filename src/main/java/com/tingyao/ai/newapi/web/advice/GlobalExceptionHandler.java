package com.tingyao.ai.newapi.web.advice;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.common.error.StartupException;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final I18nService i18nService;

    public GlobalExceptionHandler(I18nService i18nService) {
        this.i18nService = i18nService;
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, BindException.class, IllegalArgumentException.class})
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleBadRequest(Exception exception,
                                                                             HttpServletRequest request) {
        return buildErrorResponse(ErrorCode.INVALID_ARGUMENT, exception.getMessage(), request, exception);
    }

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleBusiness(BusinessException exception,
                                                                           HttpServletRequest request) {
        return buildErrorResponse(exception.getErrorCode(), exception.getMessage(), request, exception);
    }

    /** 新代码可使用消息 key，已有 BusinessException 文本路径保持不变。 */
    @ExceptionHandler(I18nBusinessException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleI18nBusiness(
            I18nBusinessException exception,
            HttpServletRequest request) {
        String message = i18nService.translate(exception.getMessageKey(), exception.getTemplateData());
        return buildErrorResponse(exception.getErrorCode(), message, request, exception);
    }

    @ExceptionHandler(StartupException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleStartup(StartupException exception,
                                                                          HttpServletRequest request) {
        String message = "Runtime startup is not ready";
        return buildErrorResponse(ErrorCode.STARTUP_ERROR, message, request, exception);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleSystem(Exception exception,
                                                                         HttpServletRequest request) {
        return buildErrorResponse(ErrorCode.SYSTEM_ERROR, "Internal server error", request, exception);
    }

    private ResponseEntity<ApiResponse<Map<String, Object>>> buildErrorResponse(ErrorCode errorCode,
                                                                                String message,
                                                                                HttpServletRequest request,
                                                                                Exception exception) {
        String requestId = RequestContextHolder.getRequestId();

        log.error("Request failed, requestId={}, path={}, method={}, errorCode={}, message={}",
                requestId,
                request.getRequestURI(),
                request.getMethod(),
                errorCode.getCode(),
                exception.getMessage(),
                exception);

        Map<String, Object> errorData = new LinkedHashMap<>();
        errorData.put("errorCode", errorCode.getCode());
        errorData.put("status", errorCode.getHttpStatus().value());

        return ResponseEntity.status(resolveHttpStatus(errorCode))
                .body(ApiResponse.failure(message, errorData, requestId));
    }

    private HttpStatus resolveHttpStatus(ErrorCode errorCode) {
        return errorCode.getHttpStatus();
    }
}
