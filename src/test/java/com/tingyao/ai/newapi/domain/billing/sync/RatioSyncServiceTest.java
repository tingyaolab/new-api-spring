package com.tingyao.ai.newapi.domain.billing.sync;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.model.RatioExportSnapshot;
import com.tingyao.ai.newapi.domain.billing.query.RatioExportService;
import com.tingyao.ai.newapi.domain.channel.ChannelKeyQueryService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncRequest;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncResponse;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncUpstreamRequest;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RatioSyncServiceTest {

    private final RatioSyncExecutor executor = new RatioSyncExecutor();

    @AfterEach
    void shutdownExecutor() {
        executor.shutdown();
    }

    @Test
    void parsesType1RatioConfig() throws Exception {
        RatioSyncService service = serviceWithBody("{\"success\":true,\"data\":{\"model_ratio\":{\"model-a\":2}}}");

        RatioSyncResponse response = service.fetch(customRequest("https://upstream.example", "/api/ratio_config"));

        assertThat(response.getTestResults()).extracting("status").containsExactly("success");
        assertThat(response.getDifferences()).containsKey("model-a");
        assertThat(response.getDifferences().get("model-a")).containsKey("model_ratio");
    }

    @Test
    void parsesType2PricingListAndMarksFallbackAsUntrusted() throws Exception {
        String body = "{\"success\":true,\"data\":[{\"model_name\":\"model-a\",\"quota_type\":0,\"model_ratio\":37.5,\"completion_ratio\":1}]}";
        RatioSyncService service = serviceWithBody(body);

        RatioSyncResponse response = service.fetch(customRequest("https://upstream.example", "/api/pricing"));

        assertThat(response.getDifferences().get("model-a").get("model_ratio").getConfidence())
                .containsEntry("custom", false);
    }

    @Test
    void parsesOpenRouterUsingPersistedChannelKey() throws Exception {
        ChannelRepository repository = mock(ChannelRepository.class);
        ChannelKeyQueryService keyService = mock(ChannelKeyQueryService.class);
        SsrfProtectedRemoteContentClient client = mock(SsrfProtectedRemoteContentClient.class);
        ChannelEntity channel = new ChannelEntity();
        channel.setId(7);
        channel.setName("openrouter");
        channel.setBaseUrl("https://openrouter.ai");
        when(repository.listByIds(List.of(7))).thenReturn(List.of(channel));
        when(keyService.getRawKey(7)).thenReturn("secret");
        RemoteContentResponse upstreamResponse = response(
                "{\"data\":[{\"id\":\"model-a\",\"pricing\":{\"prompt\":\"0.000001\",\"completion\":\"0.000002\"}}]}");
        when(client.get(eq("https://openrouter.ai/v1/models"), anyMap(), any(Duration.class)))
                .thenReturn(upstreamResponse);
        RatioSyncService service = createService(repository, keyService, client);
        RatioSyncRequest request = new RatioSyncRequest();
        request.setChannelIds(List.of(7));
        RatioSyncUpstreamRequest upstream = upstream("openrouter", "https://openrouter.ai", "openrouter");
        upstream.setId(7);
        request.setUpstreams(List.of(upstream));

        RatioSyncResponse response = service.fetch(request);

        assertThat(response.getDifferences().get("model-a").get("model_ratio").getUpstreams())
                .containsEntry("openrouter", new BigDecimal("0.500000"));
    }

    @Test
    void parsesModelsDevFormat() throws Exception {
        String body = "{\"provider\":{\"models\":{\"model-a\":{\"cost\":{\"input\":4,\"output\":8,\"cache_read\":1}}}}}";
        RatioSyncService service = serviceWithBody(body);

        RatioSyncResponse response = service.fetch(customRequest("https://models.dev", "https://models.dev/api.json"));

        assertThat(response.getDifferences().get("model-a").get("model_ratio").getUpstreams())
                .containsEntry("custom", new BigDecimal("2.000000000000"));
        assertThat(response.getDifferences().get("model-a")).containsKey("completion_ratio");
    }

    @Test
    void returnsNullWhenNoValidUpstreamExists() {
        RatioSyncService service = createService(mock(ChannelRepository.class), mock(ChannelKeyQueryService.class),
                mock(SsrfProtectedRemoteContentClient.class));

        assertThat(service.fetch(new RatioSyncRequest())).isNull();
    }

    private RatioSyncService serviceWithBody(String body) throws Exception {
        SsrfProtectedRemoteContentClient client = mock(SsrfProtectedRemoteContentClient.class);
        RemoteContentResponse upstreamResponse = response(body);
        when(client.get(any(String.class), anyMap(), any(Duration.class))).thenReturn(upstreamResponse);
        return createService(mock(ChannelRepository.class), mock(ChannelKeyQueryService.class), client);
    }

    private RatioSyncService createService(ChannelRepository repository, ChannelKeyQueryService keyService,
                                           SsrfProtectedRemoteContentClient client) {
        RatioExportService exportService = mock(RatioExportService.class);
        RatioExportSnapshot snapshot = new RatioExportSnapshot(Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        when(exportService.getExposedData()).thenReturn(snapshot);
        return new RatioSyncService(repository, keyService, mock(OptionService.class), exportService, client, executor,
                new ObjectMapper());
    }

    private RatioSyncRequest customRequest(String baseUrl, String endpoint) {
        RatioSyncRequest request = new RatioSyncRequest();
        request.setUpstreams(List.of(upstream("custom", baseUrl, endpoint)));
        return request;
    }

    private RatioSyncUpstreamRequest upstream(String name, String baseUrl, String endpoint) {
        RatioSyncUpstreamRequest upstream = new RatioSyncUpstreamRequest();
        upstream.setName(name);
        upstream.setBaseUrl(baseUrl);
        upstream.setEndpoint(endpoint);
        return upstream;
    }

    private RemoteContentResponse response(String body) throws Exception {
        RemoteContentResponse response = mock(RemoteContentResponse.class);
        when(response.getStatusCode()).thenReturn(200);
        when(response.getBody()).thenReturn(new ByteArrayInputStream(body.getBytes()));
        return response;
    }
}
