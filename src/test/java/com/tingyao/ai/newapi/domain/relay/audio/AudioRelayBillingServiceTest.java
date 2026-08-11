package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AudioRelayBillingServiceTest {

    @Test
    void reserveFreezesAudioRequestForTieredProbes() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        byte[] requestBody = "{\"voice\":\"alloy\"}".getBytes(StandardCharsets.UTF_8);
        ValidatedAudioRelayRequest request = new ValidatedAudioRelayRequest(
                AudioRelayMode.SPEECH, "tts-1", "mp3", "hello", "{}")
                .withRequestContext(requestBody, Map.of("X-Billing", "premium"));
        ChannelEntity channel = new ChannelEntity();
        channel.setType(1);
        AudioRelayContext context = new AudioRelayContext(
                tokenContext(), request, "default", "tts-1", "tts-1", null, channel);

        billingService.reserve(context);

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getTieredRequestInput().getHeader("x-billing"))
                .isEqualTo("premium");
        assertThat(requestCaptor.getValue().getTieredRequestInput().getBody()).isEqualTo(requestBody);
    }

    @Test
    void reserveUsesAudioRequestEstimateInsteadOfFixedOneToken() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        ChannelEntity channel = new ChannelEntity();
        channel.setType(1);
        AudioRelayContext context = new AudioRelayContext(
                tokenContext(), new ValidatedAudioRelayRequest(AudioRelayMode.TRANSLATION, "whisper-1", "json"),
                "default", "whisper-1", "whisper-1", null, channel);

        billingService.reserve(context, new AudioRelayUsageSnapshot(0, 0, 33, 0, 33));

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getPromptTokens()).isEqualTo(33);
    }

    @Test
    void tieredSettlementKeepsAudioInTotalsWhenExpressionDoesNotUseDetails() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        BillingSession billingSession = new BillingSession(1, 2, tieredSnapshot("p + c"));

        billingService.settle(billingSession, new AudioRelayUsageSnapshot(10, 5, 3, 2, 20));

        // Go 先使用 prompt/completion 总量；未引用 ai/ao 时不能只计文本。
        verify(billingSessionService).settle(billingSession, 20);
    }

    @Test
    void tieredSettlementSubtractsAudioFromTotalsWhenExpressionUsesDetails() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        BillingSession billingSession = new BillingSession(1, 2, tieredSnapshot("p + c + ai * 10 + ao * 10"));

        billingService.settle(billingSession, new AudioRelayUsageSnapshot(10, 5, 3, 2, 20));

        verify(billingSessionService).settle(billingSession, 65);
    }

    @Test
    void realtimeTieredSettlementDoesNotExposeAudioDetailVariables() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        BillingSession billingSession = new BillingSession(1, 2, tieredSnapshot("p + c + ai * 10 + ao * 10"));

        billingService.settleRealtime(billingSession, new AudioRelayUsageSnapshot(10, 5, 3, 2, 20));

        // Go PostWssConsumeQuota 只传 P/C/Len，不传音频明细变量。
        verify(billingSessionService).settle(billingSession, 20);
    }

    @Test
    void fixedPriceSettlementDoesNotRefundSuccessfulRequestWithMissingUsage() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        BillingSession billingSession = new BillingSession(1, 2, fixedPriceSnapshot());

        billingService.settle(billingSession, null);

        verify(billingSessionService).settle(billingSession, 1);
    }

    @Test
    void tieredSettlementUsesReservedPromptWhenUsageIsMissing() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        AudioRelayBillingService billingService = billingService(billingSessionService);
        BillingSession billingSession = new BillingSession(1, 2, tieredSnapshot("p", 33));

        billingService.settle(billingSession, null);

        verify(billingSessionService).settle(billingSession, 33);
    }

    private AudioRelayBillingService billingService(BillingSessionService billingSessionService) {
        return new AudioRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator());
    }

    private BillingSnapshot tieredSnapshot(String expression) {
        return tieredSnapshot(expression, 0);
    }

    private BillingSnapshot tieredSnapshot(String expression, int promptTokens) {
        return new BillingSnapshot(
                "audio-model", "default", 1, promptTokens, 0,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"), BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false,
                false, BigDecimal.ZERO, true, expression, 0, BigDecimal.valueOf(1_000_000), 1
        );
    }

    private BillingSnapshot fixedPriceSnapshot() {
        return new BillingSnapshot(
                "audio-model", "default", 1, 33, 0,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"), BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false,
                true, new BigDecimal("0.000001"), false, null, 0, BigDecimal.valueOf(1_000_000), 1
        );
    }

    private TokenContext tokenContext() {
        return new TokenContext(1, 2, "token", 100, 0, false,
                false, "", "default", false, null, -1L, false);
    }
}
