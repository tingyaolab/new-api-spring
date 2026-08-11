package com.tingyao.ai.newapi.domain.ratelimit.enums;

/** 模型请求分组限流配置的 Go 兼容校验失败类型。 */
public enum ModelRequestRateLimitGroupErrorType {
    INVALID_FORMAT,
    INVALID_LIMIT,
    LIMIT_EXCEEDS_MAX
}
