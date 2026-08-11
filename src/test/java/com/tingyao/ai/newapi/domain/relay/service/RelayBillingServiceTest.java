package com.tingyao.ai.newapi.domain.relay.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.TieredRequestInput;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayPromptTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesRelayRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.responses.ResponsesRequest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelayBillingServiceTest {

    private final BillingSessionService billingSessionService = mock(BillingSessionService.class);
    private final RelayBillingService relayBillingService = new RelayBillingService(
            billingSessionService,
            new BillingQuotaCalculator(),
            new RelayPromptTokenEstimator(),
            new TieredExpressionEvaluator()
    );
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void reserveBuildsBillingRequestFromRelayContext() {
        RelayContext relayContext = relayContext(128, 256);
        BillingSession billingSession = billingSession(256);
        when(billingSessionService.reserve(org.mockito.ArgumentMatchers.any(BillingReserveRequest.class)))
                .thenReturn(billingSession);

        BillingSession reservedSession = relayBillingService.reserve(relayContext);

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        BillingReserveRequest request = requestCaptor.getValue();
        assertThat(reservedSession).isSameAs(billingSession);
        assertThat(request.getUserId()).isEqualTo(1);
        assertThat(request.getTokenId()).isEqualTo(10);
        assertThat(request.getModelName()).isEqualTo("gpt-4o");
        assertThat(request.getGroup()).isEqualTo("default");
        assertThat(request.getPromptTokens()).isGreaterThan(0);
        assertThat(request.getMaxTokens()).isEqualTo(256);
        assertThat(request.getTieredRequestInput().getHeader("anthropic-beta")).isEqualTo("fast-mode");
        assertThat(request.getTieredRequestInput().getBody()).isNotEmpty();
    }

    @Test
    void reservePassesToolAndMultimediaTokensToBilling() throws Exception {
        RelayContext relayContext = relayContext(128, 256);
        RelayChatCompletionRequest request = relayContext.getValidatedRequest().getRequest();
        request.getMessages().get(0).setContent(objectMapper.readTree("""
                [
                  {"type":"image_url","image_url":{"url":"https://example.com/image.png"}},
                  {"type":"input_audio","input_audio":{"data":"AQID","format":"wav"}},
                  {"type":"video_url","video_url":{"url":"https://example.com/video.mp4"}},
                  {"type":"file","file":{"file_data":"data:application/pdf;base64,AQID"}}
                ]
                """));
        request.setTools(objectMapper.readTree("""
                [{"type":"function","function":{"name":"weather","description":"Get weather",
                  "parameters":{"type":"object","properties":{"city":{"type":"string"}}}}}]
                """));
        when(billingSessionService.reserve(org.mockito.ArgumentMatchers.any(BillingReserveRequest.class)))
                .thenReturn(billingSession(256));

        relayBillingService.reserve(relayContext);

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getPromptTokens()).isGreaterThan(12_804);
    }

    @Test
    void reserveUsesResponsesMediaAndMaxOutputTokens() throws Exception {
        ObjectNode rootNode = (ObjectNode) objectMapper.readTree("""
                        {"model":"gpt-4o","max_output_tokens":321,
                         "input":[{"role":"user","content":[
                           {"type":"input_text","text":"hello"},
                           {"type":"input_image","image_url":"https://example.com/image.png"},
                           {"type":"input_file","file_url":{"url":"https://example.com/file.pdf"}}]}]}
                        """);
        ResponsesRequest responsesRequest = new ResponsesRequest();
        responsesRequest.setModel("gpt-4o");
        responsesRequest.setInput(rootNode.path("input"));
        responsesRequest.setMaxOutputTokens(rootNode.path("max_output_tokens"));
        ValidatedRelayChatRequest validatedRequest = new ValidatedResponsesRelayRequest(
                responsesRequest, rootNode, rootNode.toString().getBytes(StandardCharsets.UTF_8))
                .withRequestContext("/v1/responses", Map.of())
                .toRelayContextRequest();
        RelayContext relayContext = relayContext(validatedRequest);
        when(billingSessionService.reserve(org.mockito.ArgumentMatchers.any(BillingReserveRequest.class)))
                .thenReturn(billingSession(256));

        relayBillingService.reserve(relayContext);

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getPromptTokens()).isEqualTo(4_353);
        assertThat(requestCaptor.getValue().getMaxTokens()).isEqualTo(321);
    }

    @Test
    void settleUsesBillingFormulaWhenUsagePresent() {
        BillingSession billingSession = billingSession(300);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 40, 140);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 140);
    }

    @Test
    void settleUsesCompletionAndCacheRatiosWhenUsageDetailsPresent() {
        BillingSession billingSession = billingSessionWithRatios(300);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 20, 120, 10, 5, 0, 0, null);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 469);
    }

    @Test
    void settleUsesClaudeSplitCacheCreationWhenUsageSemanticIsAnthropic() {
        BillingSession billingSession = claudeBillingSession(3000);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(1000, 200, 1200, 100, 50, 10, 20, 0, 0, "anthropic");

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 1488);
    }

    @Test
    void settleInfersOpenRouterClaudeCacheCreationFromCost() {
        BillingSession billingSession = openRouterClaudeBillingSession(3000);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(
                2604,
                383,
                2987,
                2432,
                0,
                0,
                0,
                0,
                0,
                0,
                "anthropic",
                new BigDecimal("0.0016464")
        );

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 823);
    }

    @Test
    void settleUsesEstimatedPromptTokensWhenUsageMissing() {
        BillingSession billingSession = billingSession(300);

        relayBillingService.settle(billingSession, null);

        verify(billingSessionService).settle(billingSession, 100);
    }

    @Test
    void settleUsesFixedModelPriceWhenSnapshotIsPriceMode() {
        BillingSession billingSession = priceModeBillingSession(1500);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 40, 140);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 1500);
    }

    @Test
    void settleUsesFixedModelPriceWhenUsageMissing() {
        BillingSession billingSession = priceModeBillingSession(1500);

        relayBillingService.settle(billingSession, null);

        verify(billingSessionService).settle(billingSession, 1500);
    }

    @Test
    void settleAddsFrozenToolSurchargeWhenUsagePresent() {
        BillingSession billingSession = billingSessionWithToolSurcharge(300, 12500);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 40, 140);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 12640);
    }

    @Test
    void settleUsesTieredExpressionWhenSnapshotIsTieredMode() {
        BillingSession billingSession = tieredBillingSession(1);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(1000, 200, 1200);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 1400);
    }

    @Test
    void settleUsesEstimatedPromptTokensForTieredExpressionWhenUsageMissing() {
        BillingSession billingSession = tieredBillingSession(1);

        relayBillingService.settle(billingSession, null);

        verify(billingSessionService).settle(billingSession, 1000);
    }

    @Test
    void settleUsesFrozenRequestProbeAndRecordsMatchedTier() {
        BillingSession billingSession = requestAwareTieredBillingSession();
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(100, 10, 110);

        relayBillingService.settle(billingSession, usageSnapshot);

        verify(billingSessionService).settle(billingSession, 300);
        assertThat(billingSession.getEstimatedTier()).isEqualTo("fast");
        assertThat(billingSession.getMatchedTier()).isEqualTo("fast");
    }

    @Test
    void settleSaturatesOversizedQuotaAndRecordsClampOnSession() {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o", "default", 1, 1, BigDecimal.valueOf(2), BigDecimal.ONE,
                BigDecimal.valueOf(500000), 1);
        BillingSession billingSession = new BillingSession(1, 10, snapshot);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(
                Integer.MAX_VALUE, 0, Integer.MAX_VALUE);

        int actualQuota = relayBillingService.settle(billingSession, usageSnapshot);

        assertThat(actualQuota).isEqualTo(Integer.MAX_VALUE);
        assertThat(billingSession.getQuotaClamp()).isNotNull();
        verify(billingSessionService).settle(billingSession, Integer.MAX_VALUE);
    }

    private RelayContext relayContext(Integer maxTokens, Integer maxCompletionTokens) {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage message = new com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage();
        message.setRole("user");
        message.setContent(TextNode.valueOf("hello"));
        request.setMessages(java.util.List.of(message));
        request.setMaxTokens(maxTokens);
        request.setMaxCompletionTokens(maxCompletionTokens);
        byte[] rawBody = "{\"service_tier\":\"fast\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                request, null, rawBody, "/v1/chat/completions", Map.of("Anthropic-Beta", " fast-mode "));

        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(100);
        AbilityEntity abilityEntity = new AbilityEntity();
        return new RelayContext(
                tokenContext(),
                validatedRequest,
                "default",
                "gpt-4o",
                "gpt-4o",
                0,
                abilityEntity,
                channelEntity
        );
    }

    private RelayContext relayContext(ValidatedRelayChatRequest validatedRequest) {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(100);
        return new RelayContext(
                tokenContext(),
                validatedRequest,
                "default",
                "gpt-4o",
                "gpt-4o",
                0,
                new AbilityEntity(),
                channelEntity
        );
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "token", 1000, 0, false, false, null, "default", false, null, -1L, false);
    }

    private BillingSession billingSession(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o",
                "default",
                100,
                reservedQuota,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession billingSessionWithRatios(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o",
                "default",
                100,
                reservedQuota,
                new BigDecimal("2"),
                new BigDecimal("1.5"),
                new BigDecimal("3"),
                new BigDecimal("0.5"),
                new BigDecimal("1.25"),
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession claudeBillingSession(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "claude-3-7-sonnet",
                "default",
                1000,
                reservedQuota,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("2"),
                new BigDecimal("0.1"),
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession openRouterClaudeBillingSession(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "anthropic/claude-sonnet-4",
                "default",
                20,
                2604,
                reservedQuota,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("0.1"),
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession priceModeBillingSession(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "fixed-model",
                "vip",
                null,
                100,
                reservedQuota,
                BigDecimal.ZERO,
                new BigDecimal("1.5"),
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ONE,
                false,
                false,
                true,
                new BigDecimal("0.002"),
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession billingSessionWithToolSurcharge(int reservedQuota, int toolSurchargeQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "gpt-4o-mini",
                "default",
                null,
                100,
                reservedQuota,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ONE,
                false,
                false,
                false,
                BigDecimal.ZERO,
                false,
                null,
                toolSurchargeQuota,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession tieredBillingSession(int reservedQuota) {
        BillingSnapshot snapshot = new BillingSnapshot(
                "tiered-model",
                "default",
                null,
                1000,
                200,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ONE,
                BigDecimal.ONE,
                new BigDecimal("1.25"),
                new BigDecimal("1.25"),
                new BigDecimal("2"),
                BigDecimal.ONE,
                BigDecimal.ZERO,
                BigDecimal.ONE,
                BigDecimal.ONE,
                false,
                false,
                false,
                BigDecimal.ZERO,
                true,
                "p * 2 + c * 4",
                0,
                BigDecimal.valueOf(500000),
                reservedQuota
        );
        return new BillingSession(1, 10, snapshot);
    }

    private BillingSession requestAwareTieredBillingSession() {
        BillingSnapshot snapshot = new BillingSnapshot(
                "tiered-model", "default", null, 100, 10,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"),
                BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE,
                false, false, false, BigDecimal.ZERO, true,
                "param(\"service_tier\") == \"fast\" ? tier(\"fast\", p * 4 + c * 20)"
                        + " : tier(\"normal\", p)",
                0, BigDecimal.valueOf(500000), 50);
        TieredRequestInput requestInput = new TieredRequestInput(
                Map.of(), "{\"service_tier\":\"fast\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new BillingSession(1, 10, snapshot, null, requestInput, "fast");
    }
}
