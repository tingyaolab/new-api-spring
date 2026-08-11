package com.tingyao.ai.newapi.domain.channel.test;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelEnableService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChannelTestServiceTest {

    private ChannelRepository channelRepository;
    private ChannelTestClient channelTestClient;
    private ChannelEnableService channelEnableService;
    private ChannelTestLogRecordService channelTestLogRecordService;
    private ChannelTestService service;

    @BeforeEach
    void setUp() {
        channelRepository = mock(ChannelRepository.class);
        channelTestClient = mock(ChannelTestClient.class);
        channelEnableService = mock(ChannelEnableService.class);
        channelTestLogRecordService = mock(ChannelTestLogRecordService.class);
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(anyString())).thenReturn("Invalid input");
        service = new ChannelTestService(channelRepository, channelTestClient, channelEnableService,
                channelTestLogRecordService, i18nService);
    }

    @Test
    void testChannelThrowsWhenIdMissing() {
        assertThatThrownBy(() -> service.testChannel(null, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void testChannelThrowsWhenChannelNotFound() {
        when(channelRepository.findById(1)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.testChannel(1, null))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void testChannelRejectsUnsupportedChannelType() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(9, null, null)));
        ChannelTestOutcome outcome = service.testChannel(1, null);
        assertThat(outcome.isSuccess()).isFalse();
        assertThat(outcome.getErrorCode()).isEqualTo("channel_type_unsupported");
        verify(channelTestClient, never()).send(any(), anyString(), any(), anyBoolean());
        verify(channelEnableService, never()).enableIfEligible(anyInt(), anyBoolean());
    }

    @Test
    void testChannelReturnsFailureOnLocalError() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.localError("network down", 12L));
        ChannelTestOutcome outcome = service.testChannel(1, null);
        assertThat(outcome.isSuccess()).isFalse();
        assertThat(outcome.getMessage()).isEqualTo("network down");
        assertThat(outcome.getTimeMs()).isEqualTo(12L);
        verify(channelEnableService, never()).enableIfEligible(anyInt(), anyBoolean());
    }

    @Test
    void testChannelReturnsFailureOnUpstreamNon2xx() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(401, "{\"error\":{\"message\":\"invalid\"}}", 5L)
                        .withUsingKey("sk-test"));
        ChannelTestOutcome outcome = service.testChannel(1, null);
        assertThat(outcome.isSuccess()).isFalse();
        assertThat(outcome.getErrorCode()).isEqualTo("upstream_status_401");
        assertThat(outcome.getUpstreamStatusCode()).isEqualTo(401);
        assertThat(outcome.getUpstreamBody()).isEqualTo("{\"error\":{\"message\":\"invalid\"}}");
        assertThat(outcome.getUsingKey()).isEqualTo("sk-test");
        verify(channelEnableService, never()).enableIfEligible(anyInt(), anyBoolean());
    }

    @Test
    void testChannelReturnsFailureOnBodyError() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(200, "{\"error\":{\"message\":\"quota exceeded\"}}", 20L));
        when(channelTestClient.detectResponseError("{\"error\":{\"message\":\"quota exceeded\"}}", false))
                .thenReturn("quota exceeded");
        ChannelTestOutcome outcome = service.testChannel(1, null);
        assertThat(outcome.isSuccess()).isFalse();
        assertThat(outcome.getMessage()).isEqualTo("quota exceeded");
        assertThat(outcome.getErrorCode()).isEqualTo("upstream_error");
        verify(channelEnableService, never()).enableIfEligible(anyInt(), anyBoolean());
    }

    @Test
    void testChannelReturnsSuccessAndTriggersAutoEnable() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(200, "{\"id\":\"x\",\"usage\":{}}", 30L));
        when(channelTestClient.detectResponseError(anyString(), eq(false))).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(anyString(), eq(false))).thenReturn(true);

        ChannelTestOutcome outcome = service.testChannel(1, null);

        assertThat(outcome.isSuccess()).isTrue();
        assertThat(outcome.getTimeMs()).isEqualTo(30L);
        verify(channelEnableService).enableIfEligible(1, true);
        verify(channelTestLogRecordService).record(any(), eq("gpt-4o-mini"), eq(false), any(), any());
    }

    @Test
    void testChannelFallsBackToChannelModelsWhenTestModelBlank() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, null, "gpt-3.5,gpt-4")));
        when(channelTestClient.send(any(), eq("gpt-3.5"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(200, "{\"id\":\"x\",\"usage\":{}}", 10L));
        when(channelTestClient.detectResponseError(anyString(), eq(false))).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(anyString(), eq(false))).thenReturn(true);

        ChannelTestOutcome outcome = service.testChannel(1, "");

        assertThat(outcome.isSuccess()).isTrue();
    }

    @Test
    void testChannelStillReturnsSuccessWhenAutoEnableThrows() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(200, "{\"id\":\"x\",\"usage\":{}}", 15L));
        when(channelTestClient.detectResponseError(anyString(), eq(false))).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(anyString(), eq(false))).thenReturn(true);
        when(channelEnableService.enableIfEligible(1, true))
                .thenThrow(new RuntimeException("boom"));

        ChannelTestOutcome outcome = service.testChannel(1, null);

        assertThat(outcome.isSuccess()).isTrue();
    }

    @Test
    void testChannelSupportsStreamRequest() {
        String streamBody = "data: {\"choices\":[{\"delta\":{\"content\":\"hi\"}}]}\n\n";
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(true)))
                .thenReturn(ChannelTestClientResult.upstream(200, streamBody, 25L));
        when(channelTestClient.detectResponseError(streamBody, true)).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(streamBody, true)).thenReturn(true);

        ChannelTestOutcome outcome = service.testChannel(1, null, true);

        assertThat(outcome.isSuccess()).isTrue();
        assertThat(outcome.getTimeMs()).isEqualTo(25L);
        verify(channelTestClient).send(any(), eq("gpt-4o-mini"), isNull(), eq(true));
    }

    @Test
    void testChannelForwardsEndpointTypeForGeminiChannel() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(24, "gemini-2.5-flash", null)));
        when(channelTestClient.send(any(), eq("gemini-2.5-flash"), eq("gemini"), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(
                        200, "{\"usageMetadata\":{\"promptTokenCount\":1}}", 12L));
        when(channelTestClient.detectResponseError(anyString(), eq(false))).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(anyString(), eq(false))).thenReturn(true);

        ChannelTestOutcome outcome = service.testChannel(1, null, "gemini", false);

        assertThat(outcome.isSuccess()).isTrue();
        verify(channelTestClient).send(any(), eq("gemini-2.5-flash"), eq("gemini"), eq(false));
    }

    @Test
    void testChannelRejectsNonStreamResponseWithoutUsage() {
        when(channelRepository.findById(1)).thenReturn(Optional.of(channel(1, "gpt-4o-mini", null)));
        when(channelTestClient.send(any(), eq("gpt-4o-mini"), isNull(), eq(false)))
                .thenReturn(ChannelTestClientResult.upstream(200, "{\"id\":\"x\"}", 9L));
        when(channelTestClient.detectResponseError(anyString(), eq(false))).thenReturn(null);
        when(channelTestClient.hasRequiredUsage(anyString(), eq(false))).thenReturn(false);

        ChannelTestOutcome outcome = service.testChannel(1, null);

        assertThat(outcome.isSuccess()).isFalse();
        assertThat(outcome.getErrorCode()).isEqualTo("channel_test_usage_missing");
        verify(channelEnableService, never()).enableIfEligible(anyInt(), anyBoolean());
    }

    private ChannelEntity channel(int type, String testModel, String models) {
        ChannelEntity entity = new ChannelEntity();
        entity.setId(1);
        entity.setType(type);
        entity.setName("test-channel");
        entity.setStatus(1);
        entity.setAutoBan(1);
        entity.setBaseUrl("https://example.com");
        entity.setKeyCiphertext("plain-key");
        entity.setKeyNonce(null);
        entity.setTestModel(testModel);
        entity.setModels(models);
        return entity;
    }
}
