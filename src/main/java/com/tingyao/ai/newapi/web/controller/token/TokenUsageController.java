package com.tingyao.ai.newapi.web.controller.token;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class TokenUsageController {

    @GetMapping({"/api/usage/token", "/api/usage/token/"})
    public Map<String, Object> getTokenUsage() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("object", "token_usage");
        data.put("name", tokenContext.getTokenName());
        data.put("total_granted", safeInt(tokenContext.getRemainQuota()) + safeInt(tokenContext.getUsedQuota()));
        data.put("total_used", safeInt(tokenContext.getUsedQuota()));
        data.put("total_available", safeInt(tokenContext.getRemainQuota()));
        data.put("unlimited_quota", tokenContext.isUnlimitedQuota());
        data.put("model_limits", buildModelLimitsMap(tokenContext.getModelLimits()));
        data.put("model_limits_enabled", tokenContext.isModelLimitsEnabled());
        data.put("expires_at", tokenContext.getExpiredTime() == -1L ? 0L : tokenContext.getExpiredTime());

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("code", true);
        response.put("message", "ok");
        response.put("data", data);
        return response;
    }

    private Map<String, Boolean> buildModelLimitsMap(String modelLimits) {
        Map<String, Boolean> modelLimitMap = new LinkedHashMap<>();
        if (modelLimits == null || modelLimits.isBlank()) {
            return modelLimitMap;
        }

        String[] items = modelLimits.split(",");
        for (String item : items) {
            String normalizedItem = item.trim();
            if (!normalizedItem.isEmpty()) {
                modelLimitMap.put(normalizedItem, true);
            }
        }
        return modelLimitMap;
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }
}
