package com.tingyao.ai.newapi.domain.channel.test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.anyString;

class ChannelTestLogRecordServiceTest {

    private LogRepository logRepository;
    private ChannelTestLogRecordService service;
    private ChannelTestQuotaCalculator quotaCalculator;

    @BeforeEach
    void setUp() {
        logRepository = mock(LogRepository.class);
        quotaCalculator = mock(ChannelTestQuotaCalculator.class);
        service = new ChannelTestLogRecordService(
                logRepository,
                new ObjectMapper(),
                Clock.fixed(Instant.ofEpochSecond(123456789L), ZoneOffset.UTC),
                quotaCalculator,
                new TokenHashService()
        );
    }

    @Test
    void recordWritesConsumeLogWithUsageTokensButWithoutQuotaCharge() {
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        when(quotaCalculator.calculate("gpt-4o-mini", 3, 5)).thenReturn(28);
        ChannelTestClientResult clientResult = ChannelTestClientResult.upstream(
                200,
                "{\"usage\":{\"prompt_tokens\":3,\"completion_tokens\":5,\"total_tokens\":8}}",
                42L
        ).withUsingKey("sk-secret-test-key");

        service.record(channel(), "gpt-4o-mini", false, clientResult, ChannelTestOutcome.success(42L));

        ArgumentCaptor<LogEntity> captor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(captor.capture());
        LogEntity logEntity = captor.getValue();
        assertThat(logEntity.getType()).isEqualTo(2);
        assertThat(logEntity.getContent()).isEqualTo("Channel test succeeded");
        assertThat(logEntity.getQuota()).isEqualTo(28);
        assertThat(logEntity.getPromptTokens()).isEqualTo(3);
        assertThat(logEntity.getCompletionTokens()).isEqualTo(5);
        assertThat(logEntity.getUseTime()).isEqualTo(42);
        assertThat(logEntity.getCreatedAt()).isEqualTo(123456789L);
        assertThat(logEntity.getOther()).contains(
                "\"channel_test\":true", "\"quota_charged\":false", "\"settled_quota\":28",
                "\"using_key_fingerprint\"")
                .doesNotContain("sk-secret-test-key");
    }

    @Test
    void recordWritesErrorLogForFailedChannelTest() {
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        ChannelTestClientResult clientResult = ChannelTestClientResult.upstream(401, "{}", 10L);
        ChannelTestOutcome outcome = ChannelTestOutcome.upstreamFailure(
                "Upstream returned status code 401",
                10L,
                "upstream_status_401",
                401,
                "{}",
                "sk-test"
        );

        service.record(channel(), "gpt-4o-mini", false, clientResult, outcome);

        ArgumentCaptor<LogEntity> captor = ArgumentCaptor.forClass(LogEntity.class);
        verify(logRepository).insert(captor.capture());
        LogEntity logEntity = captor.getValue();
        assertThat(logEntity.getType()).isEqualTo(5);
        assertThat(logEntity.getContent()).contains("Channel test failed");
        assertThat(logEntity.getQuota()).isZero();
        assertThat(logEntity.getOther()).contains("\"upstream_status\":401", "upstream_status_401");
        verify(quotaCalculator, never()).calculate(anyString(), org.mockito.ArgumentMatchers.anyInt(),
                org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void recordSkipsWhenPersistenceUnavailable() {
        when(logRepository.isPersistenceAvailable()).thenReturn(false);

        service.record(channel(), "gpt-4o-mini", false, null, ChannelTestOutcome.success(1L));

        verify(logRepository, never()).insert(org.mockito.ArgumentMatchers.any());
    }

    private ChannelEntity channel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(7);
        channel.setType(1);
        return channel;
    }
}
