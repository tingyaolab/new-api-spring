package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.quota.QuotaDataAggregateRequest;
import com.tingyao.ai.newapi.domain.quota.QuotaDataService;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.helper.RelayFallbackUsageEstimator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayPromptTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayUsageExtractor;
import com.tingyao.ai.newapi.domain.relay.log.RelayLogRecordService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Instant;

@Service
public class RelayPostActionService {

    private static final Logger log = LoggerFactory.getLogger(RelayPostActionService.class);

    private final RelayUsageExtractor relayUsageExtractor;
    private final RelayFallbackUsageEstimator relayFallbackUsageEstimator;
    private final RelayPromptTokenEstimator relayPromptTokenEstimator;
    private final RelayLogRecordService relayLogRecordService;
    private final QuotaDataService quotaDataService;
    private final UserRepository userRepository;
    private final NewApiProperties newApiProperties;
    private final Clock clock;

    public RelayPostActionService(RelayUsageExtractor relayUsageExtractor,
                                  RelayFallbackUsageEstimator relayFallbackUsageEstimator,
                                  RelayPromptTokenEstimator relayPromptTokenEstimator,
                                  RelayLogRecordService relayLogRecordService,
                                  QuotaDataService quotaDataService,
                                  UserRepository userRepository,
                                  NewApiProperties newApiProperties,
                                  Clock clock) {
        this.relayUsageExtractor = relayUsageExtractor;
        this.relayFallbackUsageEstimator = relayFallbackUsageEstimator;
        this.relayPromptTokenEstimator = relayPromptTokenEstimator;
        this.relayLogRecordService = relayLogRecordService;
        this.quotaDataService = quotaDataService;
        this.userRepository = userRepository;
        this.newApiProperties = newApiProperties;
        this.clock = clock;
    }

    public RelayUsageSnapshot recordNonStreamResult(RelayContext relayContext,
                                                    RelayHttpResponse relayHttpResponse,
                                                    long latencyMillis) {
        RelayUsageSnapshot usageSnapshot = resolveNonStreamUsage(relayContext, relayHttpResponse);
        recordNonStreamResult(relayContext, relayHttpResponse, usageSnapshot, latencyMillis);
        return usageSnapshot;
    }

    public RelayUsageSnapshot resolveNonStreamUsage(RelayContext relayContext,
                                                    RelayHttpResponse relayHttpResponse) {
        if (relayHttpResponse == null) {
            return null;
        }
        RelayUsageSnapshot upstreamUsage = relayUsageExtractor.extractNonStreamUsage(relayHttpResponse.getUsageBody());
        if (!isSuccessfulStatus(relayHttpResponse.getStatusCode().value())) {
            return upstreamUsage;
        }
        return relayFallbackUsageEstimator.resolveNonStream(
                relayContext.getUpstreamModel(),
                relayHttpResponse.getUsageBody(),
                resolveEstimatedPromptTokens(relayContext),
                upstreamUsage
        );
    }

    public void recordNonStreamResult(RelayContext relayContext,
                                      RelayHttpResponse relayHttpResponse,
                                      RelayUsageSnapshot usageSnapshot,
                                      long latencyMillis) {
        recordResult(
                relayContext,
                relayHttpResponse.getStatusCode().value(),
                relayHttpResponse.getHeaders(),
                relayHttpResponse.getUpstreamRequestId(),
                usageSnapshot,
                latencyMillis
        );
    }

    public RelayUsageSnapshot extractStreamUsage(String sseLine) {
        return relayUsageExtractor.extractStreamUsageLine(sseLine);
    }

    public String extractStreamOutput(String sseLine) {
        return relayFallbackUsageEstimator.extractStreamOutput(sseLine);
    }

    public RelayUsageSnapshot resolveStreamUsage(RelayContext relayContext,
                                                 RelayUsageSnapshot upstreamUsage,
                                                 String outputText) {
        return relayFallbackUsageEstimator.resolveStream(
                relayContext.getUpstreamModel(),
                outputText,
                resolveEstimatedPromptTokens(relayContext),
                upstreamUsage
        );
    }

    public void recordFailure(RelayContext relayContext, Exception exception, long latencyMillis) {
        recordResult(relayContext, 502, HttpHeaders.EMPTY, null, null, latencyMillis, false, exception.getMessage());
    }

    public RelayUsageSnapshot recordBufferedStreamResult(RelayContext relayContext,
                                                         int upstreamStatus,
                                                         HttpHeaders headers,
                                                         String upstreamRequestId,
                                                         String responseBody,
                                                         long latencyMillis,
                                                         String streamFailureReason) {
        RelayUsageSnapshot usageSnapshot = null;
        if (isSuccessfulStatus(upstreamStatus)) {
            RelayUsageSnapshot upstreamUsage = relayUsageExtractor.extractNonStreamUsage(responseBody);
            usageSnapshot = relayFallbackUsageEstimator.resolveNonStream(
                    relayContext.getUpstreamModel(),
                    responseBody,
                    resolveEstimatedPromptTokens(relayContext),
                    upstreamUsage
            );
        }
        recordResult(
                relayContext,
                upstreamStatus,
                headers,
                upstreamRequestId,
                usageSnapshot,
                latencyMillis,
                isSuccessfulStatus(upstreamStatus),
                streamFailureReason
        );
        return usageSnapshot;
    }

    public void recordStreamResult(RelayContext relayContext,
                                   int upstreamStatus,
                                   HttpHeaders headers,
                                   String upstreamRequestId,
                                   RelayUsageSnapshot usageSnapshot,
                                   long latencyMillis,
                                   boolean streamCompleted,
                                   String streamFailureReason) {
        recordResult(
                relayContext,
                upstreamStatus,
                headers,
                upstreamRequestId,
                usageSnapshot,
                latencyMillis,
                streamCompleted,
                streamFailureReason
        );
    }

    private void recordResult(RelayContext relayContext,
                              int upstreamStatus,
                              HttpHeaders headers,
                              String upstreamRequestId,
                              RelayUsageSnapshot usageSnapshot,
                              long latencyMillis) {
        recordResult(relayContext, upstreamStatus, headers, upstreamRequestId, usageSnapshot, latencyMillis, true, null);
    }

    private void recordResult(RelayContext relayContext,
                              int upstreamStatus,
                              HttpHeaders headers,
                              String upstreamRequestId,
                              RelayUsageSnapshot usageSnapshot,
                              long latencyMillis,
                              boolean streamCompleted,
                              String streamFailureReason) {
        try {
            relayLogRecordService.record(
                    relayContext,
                    upstreamStatus,
                    headers,
                    upstreamRequestId,
                    usageSnapshot,
                    latencyMillis,
                    streamCompleted,
                    streamFailureReason
            );
        } catch (Exception exception) {
            log.error(
                    "Relay log record failed, model={}, channelId={}, upstreamStatus={}",
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    upstreamStatus,
                    exception
            );
        }
    }

    /**
     * 使用结算后的实际额度聚合看板数据。
     */
    public void aggregateSettledQuotaData(RelayContext relayContext,
                                          RelayUsageSnapshot usageSnapshot,
                                          int settledQuota) {
        if (usageSnapshot == null) {
            return;
        }

        try {
            // quota 必须与 BillingSession 的最终结算结果一致，不能写入原始 Token 总数。
            quotaDataService.aggregate(new QuotaDataAggregateRequest(
                    relayContext.getTokenContext().getUserId(),
                    resolveUsername(relayContext),
                    relayContext.getRequestModel(),
                    relayContext.getTokenContext().getTokenId(),
                    relayContext.getSelectedChannel().getId(),
                    resolveNodeName(),
                    relayContext.getEffectiveGroup(),
                    usageSnapshot.getTotalTokens(),
                    settledQuota,
                    Instant.now(clock).getEpochSecond()
            ));
        } catch (Exception exception) {
            log.error(
                    "Quota data aggregation failed, model={}, channelId={}",
                    relayContext.getRequestModel(),
                    relayContext.getSelectedChannel().getId(),
                    exception
            );
        }
    }

    private String resolveUsername(RelayContext relayContext) {
        Integer userId = relayContext.getTokenContext().getUserId();
        return userRepository.findById(userId)
                .map(UserEntity::getUsername)
                .orElse(null);
    }

    private String resolveNodeName() {
        String configuredNodeName = newApiProperties.getSystemTask().getNodeName();
        if (configuredNodeName != null && !configuredNodeName.isBlank()) {
            return configuredNodeName.trim();
        }
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException exception) {
            return "spring-node";
        }
    }

    private boolean isSuccessfulStatus(int upstreamStatus) {
        return upstreamStatus >= 200 && upstreamStatus < 300;
    }

    private int resolveEstimatedPromptTokens(RelayContext relayContext) {
        if (relayContext.getBillingSession() != null && relayContext.getBillingSession().getSnapshot() != null) {
            return relayContext.getBillingSession().getSnapshot().getPromptTokens();
        }
        if (relayContext.getValidatedRequest() == null) {
            return 0;
        }
        return relayPromptTokenEstimator.estimate(relayContext.getValidatedRequest());
    }
}
