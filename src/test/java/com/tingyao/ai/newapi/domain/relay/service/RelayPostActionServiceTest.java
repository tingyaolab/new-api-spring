package com.tingyao.ai.newapi.domain.relay.service;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.quota.QuotaDataAggregateRequest;
import com.tingyao.ai.newapi.domain.quota.QuotaDataService;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.domain.relay.helper.RelayFallbackUsageEstimator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayPromptTokenEstimator;
import com.tingyao.ai.newapi.domain.relay.helper.RelayUsageExtractor;
import com.tingyao.ai.newapi.domain.relay.log.RelayLogRecordService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RelayPostActionServiceTest {

    private RelayLogRecordService relayLogRecordService;
    private RelayUsageExtractor relayUsageExtractor;
    private RelayFallbackUsageEstimator relayFallbackUsageEstimator;
    private QuotaDataService quotaDataService;
    private UserRepository userRepository;
    private RelayPostActionService relayPostActionService;

    @BeforeEach
    void setUp() {
        relayLogRecordService = mock(RelayLogRecordService.class);
        relayUsageExtractor = mock(RelayUsageExtractor.class);
        relayFallbackUsageEstimator = mock(RelayFallbackUsageEstimator.class);
        quotaDataService = mock(QuotaDataService.class);
        userRepository = mock(UserRepository.class);
        NewApiProperties newApiProperties = new NewApiProperties();
        newApiProperties.getSystemTask().setNodeName("node-a");
        relayPostActionService = new RelayPostActionService(
                relayUsageExtractor,
                relayFallbackUsageEstimator,
                new RelayPromptTokenEstimator(),
                relayLogRecordService,
                quotaDataService,
                userRepository,
                newApiProperties,
                Clock.fixed(Instant.ofEpochSecond(3_700L), ZoneOffset.UTC));
    }

    @Test
    void aggregateSettledQuotaDataUsesSettledQuotaWithUserAndNodeDimensions() {
        UserEntity userEntity = new UserEntity();
        userEntity.setId(1);
        userEntity.setUsername("alice");
        when(userRepository.findById(1)).thenReturn(Optional.of(userEntity));

        RelayContext relayContext = relayContext();
        relayPostActionService.aggregateSettledQuotaData(
                relayContext,
                new RelayUsageSnapshot(12, 8, 20),
                32);

        ArgumentCaptor<QuotaDataAggregateRequest> requestCaptor = ArgumentCaptor.forClass(QuotaDataAggregateRequest.class);
        verify(quotaDataService).aggregate(requestCaptor.capture());
        QuotaDataAggregateRequest request = requestCaptor.getValue();
        assertThat(request.getUserId()).isEqualTo(1);
        assertThat(request.getUsername()).isEqualTo("alice");
        assertThat(request.getModelName()).isEqualTo("gpt-4o");
        assertThat(request.getTokenId()).isEqualTo(10);
        assertThat(request.getChannelId()).isEqualTo(100);
        assertThat(request.getNodeName()).isEqualTo("node-a");
        assertThat(request.getUseGroup()).isEqualTo("default");
        assertThat(request.getTokenUsed()).isEqualTo(20);
        assertThat(request.getQuota()).isEqualTo(32);
        assertThat(request.getCreatedAt()).isEqualTo(3_700L);
    }

    @Test
    void resolveNonStreamUsageDoesNotCreateFallbackForFailedResponse() {
        RelayHttpResponse relayHttpResponse = new RelayHttpResponse(
                HttpStatus.BAD_REQUEST,
                HttpHeaders.EMPTY,
                "{\"error\":\"invalid request\"}",
                "request-id"
        );

        RelayUsageSnapshot usageSnapshot = relayPostActionService.resolveNonStreamUsage(
                relayContext(),
                relayHttpResponse
        );

        assertThat(usageSnapshot).isNull();
        verifyNoInteractions(relayFallbackUsageEstimator);
    }

    private RelayContext relayContext() {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setStream(true);
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(request, null, new byte[0], "/v1/chat/completions");
        TokenContext tokenContext = new TokenContext(
                10,
                1,
                "token-a",
                1000,
                0,
                false,
                false,
                null,
                "default",
                false,
                null,
                -1L,
                false);
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(100);
        channelEntity.setType(1);
        channelEntity.setName("openai");
        return new RelayContext(tokenContext, validatedRequest, "default", "gpt-4o", "gpt-4o", 0, null, channelEntity);
    }
}
