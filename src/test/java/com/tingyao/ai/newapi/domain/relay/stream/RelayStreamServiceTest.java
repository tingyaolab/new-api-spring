package com.tingyao.ai.newapi.domain.relay.stream;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.service.RelayBillingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPostActionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RelayStreamServiceTest {

    private final RelayPostActionService relayPostActionService = mock(RelayPostActionService.class);
    private final RelayBillingService relayBillingService = mock(RelayBillingService.class);
    private final RelayUsageAccountingService relayUsageAccountingService = mock(RelayUsageAccountingService.class);
    private final RelayPerformanceSampler relayPerformanceSampler = mock(RelayPerformanceSampler.class);
    private final ChannelAffinityObservationService channelAffinityObservationService = mock(ChannelAffinityObservationService.class);
    private final RelayStreamService relayStreamService = new RelayStreamService(
            relayPostActionService,
            relayBillingService,
            relayUsageAccountingService,
            relayPerformanceSampler,
            channelAffinityObservationService
    );

    @Test
    void buildStreamResponseSettlesWhenStreamCompletesWithUsage() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(5, 7, 12);
        HttpHeaders headers = new HttpHeaders();
        String usageLine = "data: {\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":7,\"total_tokens\":12}}";
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.stream(
                HttpStatus.OK,
                headers,
                streamInput(usageLine + "\ndata: [DONE]\n"),
                "upstream-request-id"
        );

        when(relayPostActionService.extractStreamUsage(usageLine)).thenReturn(usageSnapshot);
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(37);

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext,
                upstreamResponse,
                billingSession
        );

        response.getStreamingResponseBody().writeTo(new ByteArrayOutputStream());

        verify(relayPostActionService).recordStreamResult(
                eq(relayContext),
                eq(200),
                eq(headers),
                eq("upstream-request-id"),
                eq(usageSnapshot),
                anyLong(),
                eq(true),
                isNull()
        );
        verify(relayBillingService).settle(billingSession, usageSnapshot);
        verify(relayPostActionService).aggregateSettledQuotaData(relayContext, usageSnapshot, 37);
        verify(relayUsageAccountingService).recordSettledUsage(relayContext, 37);
        verify(relayBillingService, never()).refund(billingSession);
    }

    @Test
    void buildStreamResponseRefundsWhenUpstreamReadFails() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        HttpHeaders headers = new HttpHeaders();
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.stream(
                HttpStatus.OK,
                headers,
                failingInputStream(),
                "upstream-request-id"
        );

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext,
                upstreamResponse,
                billingSession
        );

        response.getStreamingResponseBody().writeTo(new ByteArrayOutputStream());

        verify(relayPostActionService).recordStreamResult(
                eq(relayContext),
                eq(200),
                eq(headers),
                eq("upstream-request-id"),
                isNull(),
                anyLong(),
                eq(false),
                eq("upstream closed")
        );
        verify(relayBillingService).refund(billingSession);
        verify(relayBillingService, never()).settle(eq(billingSession), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void buildStreamResponseRefundsBufferedNonSuccessResponse() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        HttpHeaders headers = new HttpHeaders();
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.BAD_GATEWAY,
                headers,
                "{\"error\":\"bad gateway\"}",
                "upstream returned non-2xx response before stream started",
                "upstream-request-id"
        );

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext,
                upstreamResponse,
                billingSession
        );
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        response.getStreamingResponseBody().writeTo(outputStream);

        assertThat(outputStream.toString(StandardCharsets.UTF_8)).isEqualTo("{\"error\":\"bad gateway\"}");
        verify(relayPostActionService).recordBufferedStreamResult(
                eq(relayContext),
                eq(502),
                eq(headers),
                eq("upstream-request-id"),
                eq("{\"error\":\"bad gateway\"}"),
                anyLong(),
                eq("upstream returned non-2xx response before stream started")
        );
        verify(relayBillingService).refund(billingSession);
    }

    @Test
    void buildStreamResponseSettlesBufferedSuccessResponse() {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(3, 4, 7);
        HttpHeaders headers = new HttpHeaders();
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.buffered(
                HttpStatus.OK,
                headers,
                "{\"usage\":{\"total_tokens\":7}}",
                "upstream returned non-sse content-type for stream request",
                "upstream-request-id"
        );

        when(relayPostActionService.recordBufferedStreamResult(
                eq(relayContext),
                eq(200),
                eq(headers),
                eq("upstream-request-id"),
                eq("{\"usage\":{\"total_tokens\":7}}"),
                anyLong(),
                eq("upstream returned non-sse content-type for stream request")
        )).thenReturn(usageSnapshot);
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(21);

        relayStreamService.buildStreamResponse(relayContext, upstreamResponse, billingSession);

        verify(relayBillingService).settle(billingSession, usageSnapshot);
        verify(relayPostActionService).aggregateSettledQuotaData(relayContext, usageSnapshot, 21);
        verify(relayUsageAccountingService).recordSettledUsage(relayContext, 21);
        verify(relayBillingService, never()).refund(billingSession);
    }

    @Test
    void buildStreamResponseUsesEstimatedUsageWhenStreamOmitsUsage() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        RelayUsageSnapshot fallbackUsage = new RelayUsageSnapshot(5, 2, 7);
        HttpHeaders headers = new HttpHeaders();
        String contentLine = "data: {\"choices\":[{\"delta\":{\"content\":\"hello\"}}]}";
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.stream(
                HttpStatus.OK,
                headers,
                streamInput(contentLine + "\ndata: [DONE]\n"),
                "upstream-request-id"
        );

        when(relayPostActionService.extractStreamOutput(contentLine)).thenReturn("hello");
        when(relayPostActionService.resolveStreamUsage(relayContext, null, "hello")).thenReturn(fallbackUsage);
        when(relayBillingService.settle(billingSession, fallbackUsage)).thenReturn(19);

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext,
                upstreamResponse,
                billingSession
        );
        response.getStreamingResponseBody().writeTo(new ByteArrayOutputStream());

        verify(relayBillingService).settle(billingSession, fallbackUsage);
        verify(relayPostActionService).recordStreamResult(
                eq(relayContext), eq(200), eq(headers), eq("upstream-request-id"), eq(fallbackUsage),
                anyLong(), eq(true), isNull());
        verify(relayPostActionService).aggregateSettledQuotaData(relayContext, fallbackUsage, 19);
        verify(relayUsageAccountingService).recordSettledUsage(relayContext, 19);
    }

    @Test
    void buildStreamResponseUsesProtocolLineProcessorForOutputAndUsage() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(9, 4, 13, 2, 0, 0, 0, 0, 0, 0, "anthropic", null);
        HttpHeaders headers = new HttpHeaders();
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.stream(
                HttpStatus.OK,
                headers,
                streamInput("event: ignored\ndata: payload\n\n"),
                "upstream-request-id"
        );
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(22);

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext,
                upstreamResponse,
                billingSession,
                System.currentTimeMillis(),
                line -> "data: payload".equals(line)
                        ? RelayStreamProcessedLine.forward("event: message_delta\ndata: transformed\n\n", usageSnapshot)
                        : RelayStreamProcessedLine.suppress()
        );
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        response.getStreamingResponseBody().writeTo(outputStream);

        assertThat(outputStream.toString(StandardCharsets.UTF_8))
                .isEqualTo("event: message_delta\ndata: transformed\n\n");
        verify(relayBillingService).settle(billingSession, usageSnapshot);
        verify(relayPostActionService).recordStreamResult(
                eq(relayContext), eq(200), eq(headers), eq("upstream-request-id"), eq(usageSnapshot),
                anyLong(), eq(true), isNull());
    }

    @Test
    void buildStreamResponseWritesProtocolProcessorFinalOutput() throws Exception {
        RelayContext relayContext = relayContext();
        BillingSession billingSession = mock(BillingSession.class);
        RelayUsageSnapshot usageSnapshot = new RelayUsageSnapshot(4, 2, 6);
        HttpHeaders headers = new HttpHeaders();
        RelayStreamUpstreamResponse upstreamResponse = RelayStreamUpstreamResponse.stream(
                HttpStatus.OK, headers, streamInput("data: buffered\n"), "upstream-request-id");
        RelayStreamLineProcessor lineProcessor = mock(RelayStreamLineProcessor.class);
        when(lineProcessor.process("data: buffered")).thenReturn(RelayStreamProcessedLine.suppress());
        when(lineProcessor.finish()).thenReturn(RelayStreamProcessedLine.forward(
                "event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n", usageSnapshot));
        when(relayBillingService.settle(billingSession, usageSnapshot)).thenReturn(12);

        RelayStreamHttpResponse response = relayStreamService.buildStreamResponse(
                relayContext, upstreamResponse, billingSession, System.currentTimeMillis(), lineProcessor);
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        response.getStreamingResponseBody().writeTo(outputStream);

        assertThat(outputStream.toString(StandardCharsets.UTF_8))
                .isEqualTo("event: message_stop\ndata: {\"type\":\"message_stop\"}\n\n");
        verify(lineProcessor).finish();
        verify(relayBillingService).settle(billingSession, usageSnapshot);
    }

    private RelayContext relayContext() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setStream(true);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(request, null, new byte[0]);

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

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "token", 1000, 0, false, false, null, "default", false, null, -1L, false);
    }

    private InputStream streamInput(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    private InputStream failingInputStream() {
        InputStream inputStream = mock(InputStream.class);
        try {
            when(inputStream.read(
                    org.mockito.ArgumentMatchers.any(byte[].class),
                    org.mockito.ArgumentMatchers.anyInt(),
                    org.mockito.ArgumentMatchers.anyInt()
            )).thenThrow(new IOException("upstream closed"));
            return inputStream;
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to create failing input stream", exception);
        }
    }
}
