package com.tingyao.ai.newapi.domain.relay.route;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.StatusCodeRangeOptionKeys;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RetryDecisionServiceTest {

    private final RetryDecisionService retryDecisionService = new RetryDecisionService();

    @Test
    void shouldRetryNetworkGatewayFailureBeforeLimit() {
        boolean shouldRetry = retryDecisionService.shouldRetry(null,
                new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream request failed"), false, 0);
        assertThat(shouldRetry).isTrue();
    }

    @Test
    void shouldNotRetrySystemFailure() {
        boolean shouldRetry = retryDecisionService.shouldRetry(null,
                new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to build relay upstream body"), false, 0);
        assertThat(shouldRetry).isFalse();
    }

    @Test
    void shouldNotRetryExplicitSkipRetryFailure() {
        BusinessException failure = new BusinessException(ErrorCode.BAD_GATEWAY, "violation", 400, true);
        assertThat(retryDecisionService.shouldRetry(null, failure, false, 0)).isFalse();
    }

    @Test
    void shouldRetryServerStatusBeforeLimit() { assertThat(retryDecisionService.shouldRetry(503, null, false, 1)).isTrue(); }

    @Test
    void shouldRetryRateLimitStatusBeforeLimit() { assertThat(retryDecisionService.shouldRetry(429, null, false, 1)).isTrue(); }

    @Test
    void shouldRetryUnauthorizedStatusWhenItMatchesGoDefaultRules() { assertThat(retryDecisionService.shouldRetry(401, null, false, 0)).isTrue(); }

    @Test
    void shouldUseConfiguredAutomaticRetryStatusCodes() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue(StatusCodeRangeOptionKeys.AUTOMATIC_RETRY_STATUS_CODES)).thenReturn(Optional.of("418,500-501"));
        RetryDecisionService configuredService = new RetryDecisionService(optionService);
        assertThat(configuredService.shouldRetry(418, null, false, 0)).isTrue();
        assertThat(configuredService.shouldRetry(503, null, false, 0)).isFalse();
    }

    @Test
    void shouldAlwaysSkipRetryForGatewayTimeoutStatuses() {
        assertThat(retryDecisionService.shouldRetry(504, null, false, 0)).isFalse();
        assertThat(retryDecisionService.shouldRetry(524, null, false, 0)).isFalse();
    }

    @Test
    void shouldNotRetryRequestedChannel() { assertThat(retryDecisionService.shouldRetry(503, null, true, 0)).isFalse(); }

    @Test
    void shouldNotRetryWhenLimitReached() { assertThat(retryDecisionService.shouldRetry(503, null, false, retryDecisionService.getMaxRetryTimes())).isFalse(); }

    @Test
    void shouldContinueWithNextAutoGroupAfterGlobalRetryLimit() {
        AutoGroupRetryState state = new AutoGroupRetryState();
        assertThat(retryDecisionService.canAttemptWithAutoGroup(autoToken(true, null), retryDecisionService.getMaxRetryTimes() + 1, state)).isTrue();
    }

    @Test
    void shouldMoveToNextAutoGroupAfterCurrentGroupRetriesAreExhausted() {
        AutoGroupRetryState state = new AutoGroupRetryState();
        for (int i = 0; i < retryDecisionService.getMaxRetryTimes(); i++) { state.increaseGroupRetry(); }
        retryDecisionService.advanceAutoGroupRetry(autoToken(true, null), state);
        assertThat(state.getGroupIndex()).isEqualTo(1);
        assertThat(state.getGroupRetryIndex()).isZero();
    }

    @Test
    void shouldDisableCrossGroupRetryForSpecifiedChannel() { assertThat(retryDecisionService.allowsCrossGroupRetry(autoToken(true, 23))).isFalse(); }

    private TokenContext autoToken(boolean crossGroupRetry, Integer channelId) {
        return new TokenContext(1, 2, "token", 1000, 0, false, false, null,
                "default", "auto", crossGroupRetry, channelId, 0L, false);
    }
}
