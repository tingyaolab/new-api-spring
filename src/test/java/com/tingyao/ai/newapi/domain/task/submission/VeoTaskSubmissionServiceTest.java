package com.tingyao.ai.newapi.domain.task.submission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ChannelUpstreamException;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSessionService;
import com.tingyao.ai.newapi.domain.billing.funding.FundingSource;
import com.tingyao.ai.newapi.domain.billing.model.BillingSnapshot;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelDisableTrigger;
import com.tingyao.ai.newapi.domain.task.TaskAdapter;
import com.tingyao.ai.newapi.domain.task.TaskAdapterRegistry;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitRequest;
import com.tingyao.ai.newapi.domain.task.model.TaskSubmitResult;
import com.tingyao.ai.newapi.domain.task.model.TaskUpstreamContext;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContext;
import com.tingyao.ai.newapi.domain.task.routing.TaskRouteContextFactory;
import com.tingyao.ai.newapi.domain.task.submission.model.TaskSubmissionContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VeoTaskSubmissionServiceTest {

    @Test
    void persistsRawUpstreamDataButReturnsPublicVideoResponse() throws Exception {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        BillingSession billingSession = billingSession();
        when(billingSessionService.reserveTask(any())).thenReturn(billingSession);
        TaskSubmissionPersistenceService persistenceService = mock(TaskSubmissionPersistenceService.class);
        TaskSubmissionUsageAccountingService usageAccountingService = mock(TaskSubmissionUsageAccountingService.class);
        TaskRouteContextFactory routeContextFactory = mock(TaskRouteContextFactory.class);
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model")))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), anyInt(), any()))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), any(), anyInt(), any()))
                .thenReturn(routeContext());
        VeoTaskSubmissionService service = service(new SuccessfulAdapter(), routeContextFactory,
                billingSessionService, persistenceService, usageAccountingService, mock(ChannelDisableTrigger.class));

        TaskSubmitResult result = service.submit(token(), request());

        JsonNode publicResponse = new ObjectMapper().readTree(result.getClientResponseBody());
        assertThat(result.getTaskData()).isEqualTo("{\"name\":\"operations/upstream\"}".getBytes(StandardCharsets.UTF_8));
        assertThat(publicResponse.path("id").asText()).startsWith("task_");
        assertThat(publicResponse.path("task_id").asText()).isEqualTo(publicResponse.path("id").asText());
        assertThat(new String(result.getClientResponseBody(), StandardCharsets.UTF_8)).doesNotContain("operations/upstream");
        verify(billingSessionService).settle(billingSession, 120);
        ArgumentCaptor<TaskSubmissionContext> contextCaptor = ArgumentCaptor.forClass(TaskSubmissionContext.class);
        verify(persistenceService).persist(contextCaptor.capture(), org.mockito.ArgumentMatchers.same(result));
        verify(usageAccountingService).recordAcceptedSubmission(any(), any(), any(), any(), any());
        assertThat(contextCaptor.getValue().getChannelKey()).isEqualTo("runtime-key");
        assertThat(contextCaptor.getValue().getOtherRatios()).containsEntry("seconds", 8D);
    }

    @Test
    void refundsReservationWhenUpstreamSubmissionFails() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        BillingSession billingSession = billingSession();
        when(billingSessionService.reserveTask(any())).thenReturn(billingSession);
        TaskRouteContextFactory routeContextFactory = mock(TaskRouteContextFactory.class);
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model")))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), anyInt(), any()))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), any(), anyInt(), any()))
                .thenReturn(routeContext());
        TaskSubmissionPersistenceService persistenceService = mock(TaskSubmissionPersistenceService.class);
        TaskSubmissionUsageAccountingService usageAccountingService = mock(TaskSubmissionUsageAccountingService.class);
        VeoTaskSubmissionService service = service(new FailingAdapter(), routeContextFactory,
                billingSessionService, persistenceService, usageAccountingService, mock(ChannelDisableTrigger.class));

        assertThatThrownBy(() -> service.submit(token(), request())).isInstanceOf(IllegalStateException.class);

        verify(billingSessionService).refund(billingSession);
        verify(billingSessionService, never()).settle(any(), anyInt());
        verify(persistenceService, never()).persist(any(), any());
    }

    @Test
    void triggersChannelGovernanceForUpstreamFailure() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        BillingSession billingSession = billingSession();
        when(billingSessionService.reserveTask(any())).thenReturn(billingSession);
        TaskRouteContextFactory routeContextFactory = mock(TaskRouteContextFactory.class);
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model")))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), anyInt(), any()))
                .thenReturn(routeContext());
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), any(), anyInt(), any()))
                .thenReturn(routeContext());
        ChannelDisableTrigger channelDisableTrigger = mock(ChannelDisableTrigger.class);
        VeoTaskSubmissionService service = service(new UpstreamFailingAdapter(), routeContextFactory,
                billingSessionService, mock(TaskSubmissionPersistenceService.class),
                mock(TaskSubmissionUsageAccountingService.class), channelDisableTrigger);

        assertThatThrownBy(() -> service.submit(token(), request())).isInstanceOf(ChannelUpstreamException.class);

        verify(channelDisableTrigger, times(4)).triggerAsync(any(), org.mockito.ArgumentMatchers.eq(false),
                org.mockito.ArgumentMatchers.eq("runtime-key"), any(ChannelUpstreamException.class));
    }

    @Test
    void reusesSubmissionChainForSelectedVertexChannel() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        BillingSession billingSession = billingSession();
        when(billingSessionService.reserveTask(any())).thenReturn(billingSession);
        TaskRouteContextFactory routeContextFactory = mock(TaskRouteContextFactory.class);
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model")))
                .thenReturn(routeContext(ChannelConstants.TYPE_VERTEX_AI));
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), anyInt(), any()))
                .thenReturn(routeContext(ChannelConstants.TYPE_VERTEX_AI));
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), any(), anyInt(), any()))
                .thenReturn(routeContext(ChannelConstants.TYPE_VERTEX_AI));
        TaskSubmissionPersistenceService persistenceService = mock(TaskSubmissionPersistenceService.class);
        VeoTaskSubmissionService service = service(new SuccessfulAdapter(ChannelConstants.TYPE_VERTEX_AI), routeContextFactory,
                billingSessionService, persistenceService, mock(TaskSubmissionUsageAccountingService.class),
                mock(ChannelDisableTrigger.class));

        service.submit(token(), request());

        ArgumentCaptor<TaskSubmissionContext> contextCaptor = ArgumentCaptor.forClass(TaskSubmissionContext.class);
        verify(persistenceService).persist(contextCaptor.capture(), any());
        assertThat(contextCaptor.getValue().getChannelType()).isEqualTo(ChannelConstants.TYPE_VERTEX_AI);
        assertThat(contextCaptor.getValue().getPlatform()).isEqualTo(String.valueOf(ChannelConstants.TYPE_VERTEX_AI));
    }

    @Test
    void rejectsSoraBeforeBillingReservation() {
        BillingSessionService billingSessionService = mock(BillingSessionService.class);
        TaskRouteContextFactory routeContextFactory = mock(TaskRouteContextFactory.class);
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model")))
                .thenReturn(routeContext(55));
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), anyInt(), any()))
                .thenReturn(routeContext(55));
        when(routeContextFactory.build(any(), org.mockito.ArgumentMatchers.eq("veo-model"), any(), anyInt(), any()))
                .thenReturn(routeContext(55));
        VeoTaskSubmissionService service = service(new SuccessfulAdapter(55), routeContextFactory,
                billingSessionService, mock(TaskSubmissionPersistenceService.class),
                mock(TaskSubmissionUsageAccountingService.class), mock(ChannelDisableTrigger.class));

        assertThatThrownBy(() -> service.submit(token(), request()))
                .isInstanceOf(BusinessException.class);

        verify(billingSessionService, never()).reserveTask(any());
    }

    private VeoTaskSubmissionService service(TaskAdapter adapter,
                                                    TaskRouteContextFactory routeContextFactory,
                                                    BillingSessionService billingSessionService,
                                                    TaskSubmissionPersistenceService persistenceService,
                                                    TaskSubmissionUsageAccountingService usageAccountingService,
                                                    ChannelDisableTrigger channelDisableTrigger) {
        return new VeoTaskSubmissionService(new TaskAdapterRegistry(List.of(adapter)), routeContextFactory,
                billingSessionService, persistenceService, usageAccountingService, channelDisableTrigger, new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(1000L), ZoneOffset.UTC));
    }

    private BillingSession billingSession() {
        BillingSnapshot snapshot = new BillingSnapshot("veo-model", "default", ChannelConstants.TYPE_GEMINI,
                0, 0, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE, BigDecimal.ONE,
                false, false, true, new BigDecimal("0.001"), BigDecimal.ONE, 120);
        FundingSource fundingSource = mock(FundingSource.class);
        when(fundingSource.source()).thenReturn("wallet");
        return new BillingSession(7, 12, snapshot, fundingSource);
    }

    private TaskRouteContext routeContext() {
        return routeContext(ChannelConstants.TYPE_GEMINI);
    }

    private TaskRouteContext routeContext(int channelType) {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(24);
        channel.setType(channelType);
        channel.setBaseUrl("https://generativelanguage.googleapis.com");
        return new TaskRouteContext("default", "veo-model", "upstream-veo", channel, "runtime-key");
    }

    private TokenContext token() {
        return new TokenContext(12, 7, "task-token", 1000, 0, false, false, "", "default", false, null, 0L, false);
    }

    private TaskSubmitRequest request() {
        TaskSubmitRequest request = new TaskSubmitRequest();
        request.setAction("generate");
        request.setBodyBytes("{\"model\":\"veo-model\",\"prompt\":\"A lake\"}".getBytes(StandardCharsets.UTF_8));
        return request;
    }

    private static class SuccessfulAdapter implements TaskAdapter {

        private final int channelType;

        private SuccessfulAdapter() {
            this(ChannelConstants.TYPE_GEMINI);
        }

        private SuccessfulAdapter(int channelType) {
            this.channelType = channelType;
        }

        @Override
        public String platform() {
            return String.valueOf(channelType);
        }

        @Override
        public Map<String, Double> estimateBilling(TaskSubmitRequest request) {
            return Map.of("seconds", 8D);
        }

        @Override
        public TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
            TaskSubmitResult result = new TaskSubmitResult();
            result.setPlatform(platform());
            result.setUpstreamTaskId("encoded-upstream-task");
            result.setTaskData("{\"name\":\"operations/upstream\"}".getBytes(StandardCharsets.UTF_8));
            return result;
        }
    }

    private static class FailingAdapter extends SuccessfulAdapter {

        @Override
        public TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
            throw new IllegalStateException("upstream failed");
        }
    }

    private static class UpstreamFailingAdapter extends SuccessfulAdapter {

        @Override
        public TaskSubmitResult submit(TaskSubmitRequest request, TaskUpstreamContext upstreamContext) {
            throw new ChannelUpstreamException(503, "bad_response_status_code", false, "upstream failed");
        }
    }
}
