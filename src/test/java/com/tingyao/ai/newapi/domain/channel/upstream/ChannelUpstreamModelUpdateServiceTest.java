package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.times;

class ChannelUpstreamModelUpdateServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void checkAndPersistStagesPendingModelsAndPreservesOtherSettings() throws Exception {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelAbilityService channelAbilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelUpstreamModelUpdateService service = newService(
                channelRepository,
                upstreamModelClient,
                channelAbilityService,
                channelCacheRefreshService);
        ChannelEntity channel = channel();
        channel.setModels("gpt-4o, alias-source, old-model");
        channel.setModelMapping("{\"alias-source\":\"mapped-target\"}");
        channel.setSettings("""
                {
                  "upstream_model_update_check_enabled": true,
                  "upstream_model_update_ignored_models": ["regex:secret-.*"],
                  "keep_existing": true
                }
                """);
        when(upstreamModelClient.fetchModelIds(channel)).thenReturn(List.of(
                "gpt-4o",
                "gpt-4.1",
                "secret-alpha",
                "mapped-target"));

        ChannelUpstreamModelUpdateResult result = service.checkAndPersist(channel, true, false);

        assertThat(result.getAddModels()).containsExactly("gpt-4.1");
        assertThat(result.getRemoveModels()).containsExactly("old-model");
        assertThat(result.getAutoAddedModels()).isZero();
        ArgumentCaptor<String> settingsCaptor = ArgumentCaptor.forClass(String.class);
        verify(channelRepository).updateUpstreamModelSettings(eq(11), settingsCaptor.capture(), eq(null));
        JsonNode settings = objectMapper.readTree(settingsCaptor.getValue());
        assertThat(settings.path("keep_existing").asBoolean()).isTrue();
        assertThat(settings.path("upstream_model_update_last_check_time").asLong()).isEqualTo(123456L);
        assertThat(settings.path("upstream_model_update_last_detected_models").get(0).asText()).isEqualTo("gpt-4.1");
        assertThat(settings.path("upstream_model_update_last_removed_models").get(0).asText()).isEqualTo("old-model");
        verify(channelAbilityService, never()).rebuildChannelAbilities(channel);
        verify(channelCacheRefreshService, never()).refresh();
    }

    @Test
    void checkAndPersistAutoAppliesAddedModelsForScheduledRun() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelAbilityService channelAbilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelUpstreamModelUpdateService service = newService(
                channelRepository,
                upstreamModelClient,
                channelAbilityService,
                channelCacheRefreshService);
        ChannelEntity channel = channel();
        channel.setModels("gpt-4o");
        channel.setSettings("""
                {
                  "upstream_model_update_check_enabled": true,
                  "upstream_model_update_auto_sync_enabled": true
                }
                """);
        when(upstreamModelClient.fetchModelIds(channel)).thenReturn(List.of("gpt-4o", "gpt-4.1"));

        ChannelUpstreamModelUpdateResult result = service.checkAndPersist(channel, false, true);

        assertThat(result.getAddModels()).isEmpty();
        assertThat(result.getAutoAddedModels()).isEqualTo(1);
        assertThat(channel.getModels()).isEqualTo("gpt-4o,gpt-4.1");
        verify(channelRepository).updateUpstreamModelSettings(eq(11), org.mockito.ArgumentMatchers.anyString(), eq("gpt-4o,gpt-4.1"));
        verify(channelAbilityService).rebuildChannelAbilities(channel);
        verify(channelCacheRefreshService).refresh();
    }

    @Test
    void applyChannelChangesUsesOnlyPendingModelsAndAddWins() throws Exception {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelAbilityService channelAbilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelUpstreamModelUpdateService service = newService(
                channelRepository,
                upstreamModelClient,
                channelAbilityService,
                channelCacheRefreshService);
        ChannelEntity channel = channel();
        channel.setModels("same,old-a");
        channel.setSettings("""
                {
                  "upstream_model_update_check_enabled": true,
                  "upstream_model_update_last_detected_models": ["same", "new-b"],
                  "upstream_model_update_last_removed_models": ["same", "old-a"],
                  "upstream_model_update_ignored_models": ["same", "manual-old"]
                }
                """);

        ChannelUpstreamModelApplyResult result = service.applyChannelChanges(
                channel,
                List.of("same", "not-pending"),
                List.of("new-b", "not-pending"),
                List.of("same", "old-a", "not-pending"));

        assertThat(result.getAddedModels()).containsExactly("same");
        assertThat(result.getRemovedModels()).containsExactly("old-a");
        assertThat(result.getIgnoredModels()).containsExactly("new-b");
        assertThat(result.getRemainingModels()).isEmpty();
        assertThat(result.getRemainingRemoveModels()).containsExactly("same");
        assertThat(channel.getModels()).isEqualTo("same");
        ArgumentCaptor<String> settingsCaptor = ArgumentCaptor.forClass(String.class);
        verify(channelRepository).updateUpstreamModelSettings(eq(11), settingsCaptor.capture(), eq("same"));
        JsonNode settings = objectMapper.readTree(settingsCaptor.getValue());
        assertThat(settings.path("upstream_model_update_ignored_models").get(0).asText()).isEqualTo("manual-old");
        assertThat(settings.path("upstream_model_update_ignored_models").get(1).asText()).isEqualTo("new-b");
        assertThat(settings.path("upstream_model_update_last_detected_models")).isEmpty();
        assertThat(settings.path("upstream_model_update_last_removed_models").get(0).asText()).isEqualTo("same");
        verify(channelAbilityService).rebuildChannelAbilities(channel);
        verify(channelCacheRefreshService).refresh();
    }

    @Test
    void applyAllPendingChangesProcessesEnabledPendingChannelsAndRefreshesOnce() {
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelClient upstreamModelClient = mock(ChannelUpstreamModelClient.class);
        ChannelAbilityService channelAbilityService = mock(ChannelAbilityService.class);
        ChannelCacheRefreshService channelCacheRefreshService = mock(ChannelCacheRefreshService.class);
        ChannelUpstreamModelUpdateService service = newService(
                channelRepository,
                upstreamModelClient,
                channelAbilityService,
                channelCacheRefreshService);
        ChannelEntity first = channel();
        first.setModels("old");
        first.setSettings("""
                {
                  "upstream_model_update_check_enabled": true,
                  "upstream_model_update_last_detected_models": ["new"],
                  "upstream_model_update_last_removed_models": ["old"]
                }
                """);
        ChannelEntity second = channel();
        second.setId(12);
        second.setModels("keep");
        second.setSettings("{\"upstream_model_update_check_enabled\": false}");

        ChannelUpstreamModelApplyAllResult result = service.applyAllPendingChanges(List.of(first, second));

        assertThat(result.getProcessedChannels()).isEqualTo(1);
        assertThat(result.getAddedModels()).isEqualTo(1);
        assertThat(result.getRemovedModels()).isEqualTo(1);
        assertThat(result.getFailedChannelIds()).isEmpty();
        assertThat(first.getModels()).isEqualTo("new");
        verify(channelAbilityService).rebuildChannelAbilities(first);
        verify(channelCacheRefreshService, times(1)).refresh();
    }

    private ChannelUpstreamModelUpdateService newService(ChannelRepository channelRepository,
                                                         ChannelUpstreamModelClient upstreamModelClient,
                                                         ChannelAbilityService channelAbilityService,
                                                         ChannelCacheRefreshService channelCacheRefreshService) {
        return new ChannelUpstreamModelUpdateService(
                channelRepository,
                upstreamModelClient,
                channelAbilityService,
                channelCacheRefreshService,
                new NewApiProperties(),
                objectMapper,
                Clock.fixed(Instant.ofEpochSecond(123456L), ZoneOffset.UTC));
    }

    private ChannelEntity channel() {
        ChannelEntity channel = new ChannelEntity();
        channel.setId(11);
        channel.setType(1);
        channel.setName("openai-main");
        channel.setKeyCiphertext("sk-test");
        return channel;
    }
}
