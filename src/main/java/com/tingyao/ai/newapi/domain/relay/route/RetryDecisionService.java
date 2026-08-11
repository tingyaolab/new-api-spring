package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.StatusCodeRangeParser;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RetryDecisionService {

    private static final int MAX_RETRY_TIMES = 3;
    private static final String DEFAULT_AUTOMATIC_RETRY_STATUS_CODES =
            "100-199,300-399,401-407,409-499,500-503,505-523,525-599";

    private final OptionService optionService;

    /** 仅供未注入 Spring 容器的旧测试和独立调用使用。 */
    public RetryDecisionService() {
        this.optionService = null;
    }

    @Autowired
    public RetryDecisionService(OptionService optionService) {
        this.optionService = optionService;
    }

    public boolean shouldRetry(Integer upstreamStatus,
                               Throwable failure,
                               boolean requestedChannel,
                               int retryIndex) {
        return shouldRetry(upstreamStatus, failure, requestedChannel, retryIndex, false);
    }

    public boolean shouldRetry(Integer upstreamStatus, Throwable failure, boolean requestedChannel,
                               int retryIndex, boolean allowCrossGroupRetry) {
        return shouldRetry(upstreamStatus, failure, requestedChannel, retryIndex, allowCrossGroupRetry, false);
    }

    public boolean shouldRetry(Integer upstreamStatus, Throwable failure, boolean requestedChannel,
                               int retryIndex, boolean allowCrossGroupRetry, boolean affinitySkipRetryOnFailure) {
        if (affinitySkipRetryOnFailure && isFailureSample(upstreamStatus, failure)) {
            return false;
        }
        if (retryIndex >= MAX_RETRY_TIMES && !allowCrossGroupRetry) {
            return false;
        }
        if (requestedChannel) {
            return false;
        }
        if (failure != null) {
            return isRetryableFailure(failure);
        }
        if (upstreamStatus == null) {
            return false;
        }
        if (upstreamStatus >= 200 && upstreamStatus < 300) {
            return false;
        }
        if (upstreamStatus < 100 || upstreamStatus > 599) {
            return true;
        }
        if (isAlwaysSkipRetryStatusCode(upstreamStatus)) {
            return false;
        }
        return StatusCodeRangeParser.matches(loadRetryStatusCodeRanges(), upstreamStatus);
    }

    public int getMaxRetryTimes() {
        return MAX_RETRY_TIMES;
    }

    /** 普通重试耗尽后，仅允许 auto Token 继续当前跨组重试窗口。 */
    public boolean canAttemptWithAutoGroup(TokenContext tokenContext,
                                           int retryIndex,
                                           AutoGroupRetryState retryState) {
        if (retryIndex <= MAX_RETRY_TIMES) {
            return true;
        }
        return allowsCrossGroupRetry(tokenContext) && retryState != null
                && retryState.getGroupRetryIndex() <= MAX_RETRY_TIMES;
    }

    /** 上游失败后推进 auto 组内优先级，启用跨组重试时再切换到下一组。 */
    public void advanceAutoGroupRetry(TokenContext tokenContext, AutoGroupRetryState retryState) {
        if (retryState == null || tokenContext == null || !"auto".equals(tokenContext.getTokenGroup())) {
            return;
        }
        if (allowsCrossGroupRetry(tokenContext) && retryState.getGroupRetryIndex() >= MAX_RETRY_TIMES) {
            retryState.moveToNextGroup();
            return;
        }
        retryState.increaseGroupRetry();
    }

    public boolean allowsCrossGroupRetry(TokenContext tokenContext) {
        return tokenContext != null && tokenContext.isCrossGroupRetry()
                && "auto".equals(tokenContext.getTokenGroup())
                && tokenContext.getSpecificChannelId() == null;
    }

    private boolean isRetryableFailure(Throwable failure) {
        if (failure instanceof BusinessException businessException) {
            if (businessException.isSkipRetry()) {
                return false;
            }
            return ErrorCode.BAD_GATEWAY.equals(businessException.getErrorCode());
        }
        return true;
    }

    private boolean isFailureSample(Integer upstreamStatus, Throwable failure) {
        if (failure != null) {
            return true;
        }
        return upstreamStatus != null && (upstreamStatus < 200 || upstreamStatus >= 300);
    }

    private List<StatusCodeRangeParser.StatusCodeRange> loadRetryStatusCodeRanges() {
        String rules = DEFAULT_AUTOMATIC_RETRY_STATUS_CODES;
        if (optionService != null) {
            rules = optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES)
                    .orElse(DEFAULT_AUTOMATIC_RETRY_STATUS_CODES);
        }
        return StatusCodeRangeParser.parse(rules);
    }

    private boolean isAlwaysSkipRetryStatusCode(int statusCode) {
        return statusCode == 504 || statusCode == 524;
    }
}
