package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingQuotaCalculator;
import com.tingyao.ai.newapi.domain.billing.calculation.TieredExpressionEvaluator;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.billing.model.BillingReserveRequest;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.image.model.ValidatedImageRelayRequest;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.ImageGenerationRequest;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class ImageRelayBillingServiceTest {

    @Test
    void reserveFreezesImageRequestForTieredProbes() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        byte[] requestBody = "{\"n\":2}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ImageRelayContext context = imageRelayContext(2, requestBody, Map.of("X-Billing", "premium"));

        billingService.reserve(context);

        ArgumentCaptor<BillingReserveRequest> requestCaptor = ArgumentCaptor.forClass(BillingReserveRequest.class);
        verify(billingSessionService).reserve(requestCaptor.capture());
        assertThat(requestCaptor.getValue().getTieredRequestInput().getHeader("x-billing"))
                .isEqualTo("premium");
        assertThat(requestCaptor.getValue().getTieredRequestInput().getBody()).isEqualTo(requestBody);
    }

    @Test
    void fixedPriceSettlementUsesRequestedImageCountInsteadOfFilteredOutputCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(1, 10, fixedPriceSnapshot());

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_VERTEX_AI),
                usage(1, 258, 0)
        );

        // Go 的固定价格路径保留请求 n 作为倍率，不能因安全过滤后的实际输出数量而改写。
        verify(billingSessionService).settle(billingSession, 4500);
    }

    @Test
    void fixedPriceOpenAiSettlementUsesGeneratedImageCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_OPENAI, "gpt-image-1")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_OPENAI),
                usage(2, 10, 4)
        );

        // Go 的 OpenAI 图片处理器按响应 data 数修正固定价格 n。
        verify(billingSessionService).settle(billingSession, 3000);
    }

    @Test
    void fixedPriceOpenAiSettlementKeepsRequestedCountForInvalidResponseCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_OPENAI, "gpt-image-1")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_OPENAI),
                usage(129, 10, 4)
        );

        verify(billingSessionService).settle(billingSession, 4500);
    }

    @Test
    void fixedPriceAzureSettlementUsesGeneratedImageCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_AZURE, "dall-e-3")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_AZURE),
                usage(2, 10, 4)
        );

        verify(billingSessionService).settle(billingSession, 3000);
    }

    @Test
    void fixedPriceVolcEngineSettlementUsesGeneratedImageCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_VOLC_ENGINE, "doubao-seedream")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_VOLC_ENGINE),
                usage(2, 10, 4)
        );

        verify(billingSessionService).settle(billingSession, 3000);
    }

    @Test
    void fixedPriceAliSettlementUsesGeneratedImageCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_ALI, "qwen-image-plus")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_ALI),
                usage(2, 1, 0)
        );

        verify(billingSessionService).settle(billingSession, 3000);
    }

    @Test
    void fixedPriceReplicateSettlementKeepsRequestedImageCount() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(
                1, 10, fixedPriceSnapshot(ChannelConstants.TYPE_REPLICATE, "black-forest-labs/flux-1.1-pro")
        );

        billingService.settle(
                billingSession,
                imageRelayContext(3, ChannelConstants.TYPE_REPLICATE),
                usage(2, 1, 0)
        );

        // Go 的 Replicate 固定价格路径保留请求 n，不按实际 output 数改写。
        verify(billingSessionService).settle(billingSession, 4500);
    }

    @Test
    void ratioSettlementUsesOpenAiInputAndOutputTokens() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        ImageRelayBillingService billingService = new ImageRelayBillingService(
                billingSessionService, new BillingQuotaCalculator(), new TieredExpressionEvaluator()
        );
        BillingSession billingSession = new BillingSession(1, 1, ratioSnapshot());
        RelayUsageSnapshot tokenUsage = new RelayUsageSnapshot(
                10, 4, 14, 2, 0, 0, 0, 3, 0, 0, 0, "openai", null
        );

        billingService.settle(
                billingSession,
                imageRelayContext(1, ChannelConstants.TYPE_OPENAI),
                new ImageRelayUsageSnapshot(1, tokenUsage)
        );

        verify(billingSessionService).settle(billingSession, 20);
    }

    private BillingSnapshot fixedPriceSnapshot() {
        return fixedPriceSnapshot(ChannelConstants.TYPE_VERTEX_AI, "imagen-3.0-generate-002");
    }

    private BillingSnapshot fixedPriceSnapshot(int channelType, String model) {
        return new BillingSnapshot(
                model, "default", channelType, 1, 0,
                BigDecimal.ZERO, new BigDecimal("1.5"), BigDecimal.ONE, BigDecimal.ONE,
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"), BigDecimal.ONE,
                BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, false, false,
                true, new BigDecimal("0.002"), false, null, 0, BigDecimal.valueOf(500000), 0
        );
    }

    private BillingSnapshot ratioSnapshot() {
        return new BillingSnapshot(
                "gpt-image-1", "default", ChannelConstants.TYPE_OPENAI, 1, 0,
                BigDecimal.ONE, BigDecimal.ONE, new BigDecimal("2"), new BigDecimal("0.5"),
                new BigDecimal("1.25"), new BigDecimal("1.25"), new BigDecimal("2"),
                new BigDecimal("2"), BigDecimal.valueOf(500000), 1
        );
    }

    private ImageRelayUsageSnapshot usage(int imageCount, int promptTokens, int completionTokens) {
        return new ImageRelayUsageSnapshot(
                imageCount,
                new RelayUsageSnapshot(promptTokens, completionTokens, promptTokens + completionTokens)
        );
    }

    private ImageRelayContext imageRelayContext(int imageCount) {
        return imageRelayContext(imageCount, ChannelConstants.TYPE_VERTEX_AI);
    }

    private ImageRelayContext imageRelayContext(int imageCount, int channelType) {
        return imageRelayContext(imageCount, channelType, new byte[0], Map.of());
    }

    private ImageRelayContext imageRelayContext(int imageCount, byte[] requestBody, Map<String, String> headers) {
        return imageRelayContext(imageCount, ChannelConstants.TYPE_VERTEX_AI, requestBody, headers);
    }

    private ImageRelayContext imageRelayContext(int imageCount,
                                                int channelType,
                                                byte[] requestBody,
                                                Map<String, String> headers) {
        ImageGenerationRequest request = new ImageGenerationRequest();
        request.setModel("imagen-3.0-generate-002");
        request.setN(imageCount);
        ValidatedImageRelayRequest validatedRequest = new ValidatedImageRelayRequest(
                request, new ObjectMapper().createObjectNode(), requestBody
        ).withRequestContext("/v1/images/generations", headers);
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setType(channelType);
        TokenContext tokenContext = new TokenContext(1, 2, "token", 100, 0, false,
                false, "", "default", false, null, -1L, false);
        return new ImageRelayContext(tokenContext, validatedRequest, "default", request.getModel(), request.getModel(), null,
                channelEntity, "test-key");
    }
}
