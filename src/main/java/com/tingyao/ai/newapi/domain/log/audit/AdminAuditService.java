package com.tingyao.ai.newapi.domain.log.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.web.audit.AdminAuditResponseCapture;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.HandlerMapping;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Records the automatic audit fallback for completed administrator writes.
 * Request bodies are deliberately excluded because they can carry credentials.
 */
@Service
public class AdminAuditService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuditService.class);
    private static final int LOG_TYPE_MANAGE = 3;
    private static final String AUDIT_LOGGED_ATTRIBUTE = AdminAuditService.class.getName() + ".logged";
    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final LogRepository logRepository;
    private final AdminAuditActionResolver actionResolver;
    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;

    public AdminAuditService(LogRepository logRepository,
                             AdminAuditActionResolver actionResolver,
                             ObjectMapper objectMapper,
                             ClientIpResolver clientIpResolver) {
        this.logRepository = logRepository;
        this.actionResolver = actionResolver;
        this.objectMapper = objectMapper;
        this.clientIpResolver = clientIpResolver;
    }

    public void markRecorded(HttpServletRequest request) {
        // Detailed controller audits can opt out of the automatic fallback.
        request.setAttribute(AUDIT_LOGGED_ATTRIBUTE, Boolean.TRUE);
    }

    public void recordFallback(HttpServletRequest request,
                               HttpServletResponse response,
                               AuthContext authContext) {
        // A failed audit write must never alter the protected operation's result.
        if (!isEligible(request) || isAlreadyRecorded(request) || !logRepository.isPersistenceAvailable()) {
            return;
        }

        try {
            String method = request.getMethod();
            String route = resolveRoute(request);
            String action = actionResolver.resolve(method, route);
            LogEntity logEntity = new LogEntity();
            logEntity.setUserId(authContext.getUserId());
            logEntity.setTokenId(0);
            logEntity.setChannelId(0);
            logEntity.setType(LOG_TYPE_MANAGE);
            logEntity.setContent(method + " " + route);
            logEntity.setUsername(authContext.getUsername());
            logEntity.setQuota(0);
            logEntity.setPromptTokens(0);
            logEntity.setCompletionTokens(0);
            logEntity.setUseTime(0);
            logEntity.setIsStream(false);
            logEntity.setIp(clientIpResolver.resolve(request));
            logEntity.setOther(objectMapper.writeValueAsString(buildOther(request, response, authContext, action, method, route)));
            logEntity.setCreatedAt(Instant.now().getEpochSecond());
            logRepository.insert(logEntity);
        } catch (Exception exception) {
            // Audit persistence must not change the result of the protected operation.
            log.warn("Failed to record admin audit log, method={}, path={}", request.getMethod(), request.getRequestURI(), exception);
        }
    }

    private boolean isEligible(HttpServletRequest request) {
        return request != null && WRITE_METHODS.contains(request.getMethod());
    }

    private boolean isAlreadyRecorded(HttpServletRequest request) {
        return Boolean.TRUE.equals(request.getAttribute(AUDIT_LOGGED_ATTRIBUTE));
    }

    private Map<String, Object> buildOther(HttpServletRequest request,
                                           HttpServletResponse response,
                                           AuthContext authContext,
                                           String action,
                                           String method,
                                           String route) {
        Map<String, Object> other = new LinkedHashMap<>();
        other.put("op", buildOperation(action, method, route));
        other.put("admin_info", buildAdminInfo(authContext));
        other.put("audit_info", buildAuditInfo(request, response, method, route));
        return other;
    }

    private Map<String, Object> buildOperation(String action, String method, String route) {
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("action", action);
        if (AdminAuditActionResolver.GENERIC_ACTION.equals(action)) {
            // Generic routes need enough context for operators without serializing input data.
            Map<String, String> params = new LinkedHashMap<>();
            params.put("method", method);
            params.put("route", route);
            operation.put("params", params);
        }
        return operation;
    }

    private Map<String, Object> buildAdminInfo(AuthContext authContext) {
        Map<String, Object> adminInfo = new LinkedHashMap<>();
        adminInfo.put("admin_id", authContext.getUserId());
        adminInfo.put("admin_username", authContext.getUsername());
        adminInfo.put("admin_role", authContext.getRole());
        adminInfo.put("auth_method", authContext.isUseAccessToken() ? "access_token" : "session");
        return adminInfo;
    }

    private Map<String, Object> buildAuditInfo(HttpServletRequest request,
                                               HttpServletResponse response,
                                               String method,
                                               String route) {
        Map<String, Object> auditInfo = new LinkedHashMap<>();
        auditInfo.put("method", method);
        auditInfo.put("route", route);
        auditInfo.put("path", request.getRequestURI());
        auditInfo.put("status", response.getStatus());
        auditInfo.put("success", isResponseSuccessful(response));
        Map<String, String> pathParameters = resolvePathParameters(request);
        if (!pathParameters.isEmpty()) {
            auditInfo.put("params", pathParameters);
        }
        return auditInfo;
    }

    private boolean isResponseSuccessful(HttpServletResponse response) {
        int status = response.getStatus();
        if (status >= 400) {
            return false;
        }
        if (response instanceof AdminAuditResponseCapture responseCapture) {
            try {
                // Match Go: response success wins over a 2xx transport status.
                JsonNode root = objectMapper.readTree(new String(responseCapture.getCapturedBody(), StandardCharsets.UTF_8));
                JsonNode success = root == null ? null : root.get("success");
                if (success != null && success.isBoolean()) {
                    return success.booleanValue();
                }
            } catch (Exception ignored) {
                // Go falls back to the HTTP status when the response is not a parseable JSON object.
            }
        }
        return true;
    }

    private String resolveRoute(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern == null ? request.getRequestURI() : pattern.toString();
    }

    private Map<String, String> resolvePathParameters(HttpServletRequest request) {
        Object attribute = request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
        if (!(attribute instanceof Map<?, ?> pathVariables)) {
            return Map.of();
        }
        Map<String, String> parameters = new LinkedHashMap<>();
        // These values mirror Gin route parameters and exclude query/body values.
        for (Map.Entry<?, ?> entry : pathVariables.entrySet()) {
            parameters.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
        }
        return parameters;
    }

}
