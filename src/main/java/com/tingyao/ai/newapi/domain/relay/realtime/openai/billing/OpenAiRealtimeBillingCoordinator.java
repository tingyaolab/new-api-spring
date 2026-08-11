package com.tingyao.ai.newapi.domain.relay.realtime.openai.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.relay.audio.AudioRelayBillingService;
import com.tingyao.ai.newapi.domain.relay.realtime.model.RealtimeRouteContext;
import com.tingyao.ai.newapi.domain.relay.service.RelayUsageAccountingService;
import org.springframework.stereotype.Service;

/** 创建 OpenAI Realtime 专用的事件 usage 与增量计费会话。 */
@Service
public class OpenAiRealtimeBillingCoordinator {

    private final ObjectMapper objectMapper;
    private final AudioRelayBillingService audioRelayBillingService;
    private final OpenAiRealtimeLogRecordService logRecordService;
    private final RelayUsageAccountingService usageAccountingService;

    public OpenAiRealtimeBillingCoordinator(ObjectMapper objectMapper,
                                            AudioRelayBillingService audioRelayBillingService,
                                            OpenAiRealtimeLogRecordService logRecordService,
                                            RelayUsageAccountingService usageAccountingService) {
        this.objectMapper = objectMapper;
        this.audioRelayBillingService = audioRelayBillingService;
        this.logRecordService = logRecordService;
        this.usageAccountingService = usageAccountingService;
    }

    public OpenAiRealtimeBillingSession open(String sessionId, String requestId,
                                             RealtimeRouteContext routeContext) {
        return new OpenAiRealtimeBillingSession(sessionId, requestId, routeContext,
                audioRelayBillingService, new OpenAiRealtimeUsageAccumulator(objectMapper),
                logRecordService, usageAccountingService);
    }
}
