package com.tingyao.ai.newapi.domain.relay.stream;

import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.perf.RelayPerformanceSampler;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.service.RelayBillingService;
import com.tingyao.ai.newapi.domain.relay.service.RelayPostActionService;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import com.tingyao.ai.newapi.domain.relay.stream.model.RelayStreamProcessedLine;
import com.tingyao.ai.newapi.support.util.ClientAbortDetector;
import com.tingyao.ai.newapi.common.context.RequestContext;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

@Service
public class RelayStreamService {

    private static final Logger log = LoggerFactory.getLogger(RelayStreamService.class);

    private final RelayPostActionService relayPostActionService;
    private final RelayBillingService relayBillingService;
    private final RelayUsageAccountingService relayUsageAccountingService;
    private final RelayPerformanceSampler relayPerformanceSampler;
    private final ChannelAffinityObservationService channelAffinityObservationService;

    public RelayStreamService(RelayPostActionService relayPostActionService,
                              RelayBillingService relayBillingService,
                              RelayUsageAccountingService relayUsageAccountingService,
                              RelayPerformanceSampler relayPerformanceSampler,
                              ChannelAffinityObservationService channelAffinityObservationService) {
        this.relayPostActionService = relayPostActionService;
        this.relayBillingService = relayBillingService;
        this.relayUsageAccountingService = relayUsageAccountingService;
        this.relayPerformanceSampler = relayPerformanceSampler;
        this.channelAffinityObservationService = channelAffinityObservationService;
    }

    /**
     * 兼容既有调用方（如 Gemini 主链）不采样的入口
     */
    public RelayStreamHttpResponse buildStreamResponse(RelayContext relayContext,
                                                       RelayStreamUpstreamResponse upstreamResponse,
                                                       BillingSession billingSession) {
        return buildStream(relayContext, upstreamResponse, billingSession, 0L, false, null);
    }

    /**
     * 携带 startTime，用于性能采样（TTFT + 总延迟）
     */
    public RelayStreamHttpResponse buildStreamResponse(RelayContext relayContext,
                                                       RelayStreamUpstreamResponse upstreamResponse,
                                                       BillingSession billingSession,
                                                       long startTimeMillis) {
        return buildStream(relayContext, upstreamResponse, billingSession, startTimeMillis, true, null);
    }

    /** 协议流可替换行处理，仍复用统一的结算、日志和性能采样。 */
    public RelayStreamHttpResponse buildStreamResponse(RelayContext relayContext,
                                                       RelayStreamUpstreamResponse upstreamResponse,
                                                       BillingSession billingSession,
                                                       long startTimeMillis,
                                                       RelayStreamLineProcessor lineProcessor) {
        return buildStream(relayContext, upstreamResponse, billingSession, startTimeMillis, true, lineProcessor);
    }

    private RelayStreamHttpResponse buildStream(RelayContext relayContext,
                                                RelayStreamUpstreamResponse upstreamResponse,
                                                BillingSession billingSession,
                                                long externalStartTimeMillis,
                                                boolean samplingEnabled,
                                                RelayStreamLineProcessor lineProcessor) {
        initializeLineProcessor(relayContext, lineProcessor);
        if (upstreamResponse.hasBufferedBody()) {
            // 部分上游未开启 SSE，直接返回缓冲体
            long bufferedStart = System.currentTimeMillis();
            RelayUsageSnapshot usageSnapshot = relayPostActionService.recordBufferedStreamResult(
                    relayContext,
                    upstreamResponse.getStatusCode().value(),
                    upstreamResponse.getHeaders(),
                    upstreamResponse.getUpstreamRequestId(),
                    upstreamResponse.getBufferedBody(),
                    System.currentTimeMillis() - bufferedStart,
                    upstreamResponse.getBufferedReason()
            );
            boolean bufferedSuccess = isSuccessfulStatus(upstreamResponse.getStatusCode().value());
            completeBilling(relayContext, billingSession, upstreamResponse.getStatusCode().value(), usageSnapshot, true);
            if (samplingEnabled) {
                relayPerformanceSampler.recordStream(
                        relayContext,
                        externalStartTimeMillis,
                        0L,
                        bufferedSuccess,
                        usageSnapshot == null ? 0L : usageSnapshot.getCompletionTokens()
                );
            }
            return new RelayStreamHttpResponse(
                    upstreamResponse.getStatusCode(),
                    upstreamResponse.getHeaders(),
                    outputStream -> {
                        outputStream.write(upstreamResponse.getBufferedBody().getBytes(StandardCharsets.UTF_8));
                        outputStream.flush();
                    }
            );
        }

        RequestContext requestContext = RequestContextHolder.get().orElse(null);
        StreamingResponseBody streamingResponseBody = outputStream -> {
            bindRequestContext(requestContext);
            long streamStartMillis = samplingEnabled ? externalStartTimeMillis : System.currentTimeMillis();
            long firstResponseMillis = 0L;
            RelayUsageSnapshot latestUsage = null;
            StringBuilder fallbackOutputText = new StringBuilder();
            int upstreamStatus = upstreamResponse.getStatusCode().value();
            boolean streamCompleted = false;
            String streamFailureReason = null;
            OutputStreamWriter writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8);

            try (upstreamResponse;
                 BufferedReader reader = new BufferedReader(
                         new InputStreamReader(upstreamResponse.getBodyStream(), StandardCharsets.UTF_8)
                )) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String outputDelta = relayPostActionService.extractStreamOutput(line);
                    if (outputDelta != null && !outputDelta.isEmpty()) {
                        fallbackOutputText.append(outputDelta);
                    }
                    RelayStreamProcessedLine processedLine = processStreamLine(line, lineProcessor);
                    RelayUsageSnapshot usageSnapshot = processedLine.getUsageSnapshot();
                    if (usageSnapshot != null) {
                        latestUsage = usageSnapshot;
                    }
                    if (processedLine.getResponseContent() != null) {
                        writer.write(processedLine.getResponseContent());
                        writer.flush();
                        if (firstResponseMillis == 0L) {
                            firstResponseMillis = System.currentTimeMillis();
                        }
                    }
                }
                RelayStreamProcessedLine finalLine = finishStream(lineProcessor);
                RelayUsageSnapshot finalUsageSnapshot = finalLine.getUsageSnapshot();
                if (finalUsageSnapshot != null) {
                    latestUsage = finalUsageSnapshot;
                }
                if (finalLine.getResponseContent() != null) {
                    writer.write(finalLine.getResponseContent());
                    writer.flush();
                    if (firstResponseMillis == 0L) {
                        firstResponseMillis = System.currentTimeMillis();
                    }
                }
                streamCompleted = true;
            } catch (IOException exception) {
                if (ClientAbortDetector.isClientAbort(exception)) {
                    streamFailureReason = ClientAbortDetector.buildClientDisconnectedReason(exception);
                    log.warn("Relay stream client disconnected, model={}, channelId={}, reason={}",
                            relayContext.getRequestModel(),
                            relayContext.getSelectedChannel().getId(),
                            streamFailureReason);
                    return;
                }
                streamFailureReason = buildStreamFailureReason(exception);
                log.warn("Relay stream upstream transfer failed, model={}, channelId={}, reason={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        streamFailureReason);
                return;
            } catch (RuntimeException exception) {
                streamFailureReason = buildStreamFailureReason(exception);
                log.warn("Relay stream processing failed, model={}, channelId={}, reason={}",
                        relayContext.getRequestModel(),
                        relayContext.getSelectedChannel().getId(),
                        streamFailureReason);
                return;
            } finally {
                try {
                    if (streamCompleted && isSuccessfulStatus(upstreamStatus)) {
                        RelayUsageSnapshot resolvedUsage = relayPostActionService.resolveStreamUsage(
                                relayContext,
                                latestUsage,
                                fallbackOutputText.toString()
                        );
                        if (resolvedUsage != null) {
                            latestUsage = resolvedUsage;
                        }
                    }
                    completeBilling(relayContext, billingSession, upstreamStatus, latestUsage, streamCompleted);
                    relayPostActionService.recordStreamResult(
                            relayContext,
                            upstreamStatus,
                            upstreamResponse.getHeaders(),
                            upstreamResponse.getUpstreamRequestId(),
                            latestUsage,
                            System.currentTimeMillis() - streamStartMillis,
                            streamCompleted,
                            streamFailureReason
                    );
                    if (samplingEnabled) {
                        boolean sampleSuccess = streamCompleted && isSuccessfulStatus(upstreamStatus);
                        long outputTokens = latestUsage == null ? 0L : latestUsage.getCompletionTokens();
                        relayPerformanceSampler.recordStream(
                                relayContext,
                                streamStartMillis,
                                firstResponseMillis,
                                sampleSuccess,
                                outputTokens
                        );
                    }
                } finally {
                    clearRequestContext();
                }
            }
        };

        return new RelayStreamHttpResponse(
                upstreamResponse.getStatusCode(),
                upstreamResponse.getHeaders(),
                streamingResponseBody
        );
    }

    private void completeBilling(RelayContext relayContext,
                                 BillingSession billingSession,
                                 int upstreamStatus,
                                 RelayUsageSnapshot usageSnapshot,
                                 boolean streamCompleted) {
        if (isSuccessfulStatus(upstreamStatus) && streamCompleted) {
            int actualQuota = relayBillingService.settle(billingSession, usageSnapshot);
            relayPostActionService.aggregateSettledQuotaData(relayContext, usageSnapshot, actualQuota);
            if (hasBillableUsage(usageSnapshot)) {
                relayUsageAccountingService.recordSettledUsage(relayContext, actualQuota);
            }
            channelAffinityObservationService.observeUsage(relayContext.getAffinityPreselect(), usageSnapshot);
            return;
        }
        relayBillingService.refund(billingSession);
    }

    private boolean hasBillableUsage(RelayUsageSnapshot usageSnapshot) {
        return usageSnapshot != null && usageSnapshot.getTotalTokens() > 0;
    }

    private boolean isSuccessfulStatus(int upstreamStatus) {
        return upstreamStatus >= 200 && upstreamStatus < 300;
    }

    private RelayStreamProcessedLine processStreamLine(String line, RelayStreamLineProcessor lineProcessor) {
        if (lineProcessor != null) {
            return lineProcessor.process(line);
        }
        return RelayStreamProcessedLine.forward(line + "\n", relayPostActionService.extractStreamUsage(line));
    }

    private RelayStreamProcessedLine finishStream(RelayStreamLineProcessor lineProcessor) {
        if (lineProcessor == null) {
            return RelayStreamProcessedLine.suppress();
        }
        return lineProcessor.finish();
    }

    private void initializeLineProcessor(RelayContext relayContext, RelayStreamLineProcessor lineProcessor) {
        if (lineProcessor instanceof RelayStreamContextAwareProcessor contextAwareProcessor) {
            contextAwareProcessor.initialize(relayContext);
        }
    }

    private String buildStreamFailureReason(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return exception.getClass().getSimpleName();
        }
        if (message.length() <= 200) {
            return message;
        }
        return message.substring(0, 200);
    }

    private void bindRequestContext(RequestContext requestContext) {
        if (requestContext == null) {
            return;
        }
        RequestContextHolder.set(requestContext);
        MDC.put("requestId", requestContext.getRequestId());
    }

    private void clearRequestContext() {
        MDC.remove("requestId");
        RequestContextHolder.clear();
    }
}
