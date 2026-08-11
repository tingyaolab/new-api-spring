package com.tingyao.ai.newapi.domain.ratelimit.exception;

import com.tingyao.ai.newapi.domain.ratelimit.enums.ModelRequestRateLimitGroupErrorType;

/** 分组限流 JSON 无法按 Go map[string][2]int 语义解析。 */
public class ModelRequestRateLimitGroupParseException extends Exception {

    private final ModelRequestRateLimitGroupErrorType errorType;
    private final String group;
    private final long totalCount;
    private final long successCount;

    public ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType errorType) {
        this(errorType, "", 0, 0);
    }

    public ModelRequestRateLimitGroupParseException(ModelRequestRateLimitGroupErrorType errorType,
                                                     String group,
                                                     long totalCount,
                                                     long successCount) {
        this.errorType = errorType;
        this.group = group;
        this.totalCount = totalCount;
        this.successCount = successCount;
    }

    public ModelRequestRateLimitGroupErrorType getErrorType() {
        return errorType;
    }

    public String getGroup() {
        return group;
    }

    public long getTotalCount() {
        return totalCount;
    }

    public long getSuccessCount() {
        return successCount;
    }
}
