package com.tingyao.ai.newapi.domain.log.audit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** 记录普通用户本人发起的认证安全操作。 */
@Service
public class UserSecurityAuditService {

    private static final Logger log = LoggerFactory.getLogger(UserSecurityAuditService.class);
    private static final int LOG_TYPE_MANAGE = 3;
    private static final int LOG_TYPE_SYSTEM = 4;

    private final LogRepository logRepository;
    private final ObjectMapper objectMapper;
    private final ClientIpResolver clientIpResolver;

    public UserSecurityAuditService(LogRepository logRepository,
                                    ObjectMapper objectMapper,
                                    ClientIpResolver clientIpResolver) {
        this.logRepository = logRepository;
        this.objectMapper = objectMapper;
        this.clientIpResolver = clientIpResolver;
    }

    public void recordPasskeyRegistration(UserEntity user, HttpServletRequest request) {
        record(user, request, "user.passkey_register", "Registered a passkey");
    }

    public void recordPasskeyDeletion(UserEntity user, HttpServletRequest request) {
        record(user, request, "user.passkey_delete", "Deleted a passkey");
    }

    public void recordTwoFactorSetup(UserEntity user, HttpServletRequest request) {
        recordSystem(user, request, "Started two-factor authentication setup");
    }

    public void recordTwoFactorEnabled(UserEntity user, HttpServletRequest request) {
        recordSystem(user, request, "Enabled two-factor authentication");
    }

    public void recordTwoFactorDisabled(UserEntity user, HttpServletRequest request) {
        recordSystem(user, request, "Disabled two-factor authentication");
    }

    public void recordTwoFactorBackupCodesRegenerated(UserEntity user, HttpServletRequest request) {
        recordSystem(user, request, "Regenerated two-factor authentication backup codes");
    }

    private void record(UserEntity user, HttpServletRequest request, String action, String content) {
        record(user, request, LOG_TYPE_MANAGE, action, content);
    }

    private void recordSystem(UserEntity user, HttpServletRequest request, String content) {
        record(user, request, LOG_TYPE_SYSTEM, null, content);
    }

    private void record(UserEntity user,
                        HttpServletRequest request,
                        int logType,
                        String action,
                        String content) {
        if (user == null || !logRepository.isPersistenceAvailable()) {
            return;
        }
        try {
            LogEntity logEntity = new LogEntity();
            logEntity.setUserId(user.getId());
            logEntity.setUsername(user.getUsername());
            logEntity.setTokenId(0);
            logEntity.setChannelId(0);
            logEntity.setType(logType);
            logEntity.setContent(content);
            logEntity.setIp(clientIpResolver.resolve(request));
            logEntity.setOther(action == null ? "" : objectMapper.writeValueAsString(buildOperation(action)));
            logEntity.setQuota(0);
            logEntity.setPromptTokens(0);
            logEntity.setCompletionTokens(0);
            logEntity.setUseTime(0);
            logEntity.setIsStream(false);
            logEntity.setCreatedAt(Instant.now().getEpochSecond());
            logRepository.insert(logEntity);
        } catch (Exception exception) {
            // 审计写入失败不得影响已完成的 Passkey 安全操作。
            log.warn("Failed to record user security audit, userId={}, action={}", user.getId(), action, exception);
        }
    }

    private Map<String, Object> buildOperation(String action) {
        Map<String, Object> operation = new LinkedHashMap<>();
        operation.put("action", action);
        operation.put("params", Map.of());
        return Map.of("op", operation);
    }

}
