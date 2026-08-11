package com.tingyao.ai.newapi.web.controller.channel;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

import com.tingyao.ai.newapi.domain.channel.ChannelCommandService;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityRepairResult;
import com.tingyao.ai.newapi.domain.channel.ChannelKeyQueryService;
import com.tingyao.ai.newapi.domain.channel.ChannelQueryService;
import com.tingyao.ai.newapi.domain.channel.balance.ChannelBalanceResult;
import com.tingyao.ai.newapi.domain.channel.balance.ChannelBalanceService;
import com.tingyao.ai.newapi.domain.channel.codex.CodexChannelService;
import com.tingyao.ai.newapi.domain.channel.codex.enums.CodexWhamOperation;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexChannelResult;
import com.tingyao.ai.newapi.domain.channel.ollama.OllamaChannelService;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelResult;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestService;
import com.tingyao.ai.newapi.domain.channel.test.ChannelTestOutcome;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelModelFetchService;
import com.tingyao.ai.newapi.domain.channel.upstream.ChannelUpstreamModelUpdateService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelKeyRuntimeService;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyManageResult;
import com.tingyao.ai.newapi.domain.channel.multikey.ChannelMultiKeyStatusPage;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.relay.route.RetryDecisionService;
import com.tingyao.ai.newapi.domain.systemtask.runtime.SystemTaskService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.auth.AuthzService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import java.math.BigDecimal;
import com.tingyao.ai.newapi.web.dto.channel.ChannelCreateRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class ChannelControllerHttpTest {

    @Test
    void shouldForwardFrontendChannelTestParameters() throws Exception {
        ChannelTestService channelTestService = mock(ChannelTestService.class);
        when(channelTestService.testChannel(7, "gemini-2.5-flash", "gemini", true))
                .thenReturn(ChannelTestOutcome.success(12L));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), channelTestService);

        mockMvc.perform(get("/api/channel/test/7")
                        .param("model", "gemini-2.5-flash")
                        .param("endpoint_type", "gemini")
                        .param("stream", "true"))
                .andExpect(status().isOk());

        verify(channelTestService).testChannel(7, "gemini-2.5-flash", "gemini", true);
    }

    @Test
    void shouldAcceptFrontendCreateRouteWithoutTrailingSlash() throws Exception {
        ChannelCommandService commandService = mock(ChannelCommandService.class);
        when(commandService.createChannels(org.mockito.ArgumentMatchers.any(ChannelCreateRequest.class))).thenReturn(1);
        MockMvc mockMvc = mockMvc(commandService);

        mockMvc.perform(post("/api/channel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"single\",\"channel\":{\"type\":17,\"name\":\"qwen-tts\"}}"))
                .andExpect(status().isOk());

        verify(commandService).createChannels(org.mockito.ArgumentMatchers.any(ChannelCreateRequest.class));
    }

    @Test
    void shouldAcceptFrontendListRouteWithoutTrailingSlash() throws Exception {
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class));

        mockMvc.perform(get("/api/channel"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldAcceptFrontendTagOperationRoutes() throws Exception {
        ChannelCommandService commandService = mock(ChannelCommandService.class);
        MockMvc mockMvc = mockMvc(commandService);

        mockMvc.perform(post("/api/channel/tag/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tag\":\"voice\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/channel/tag/disabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tag\":\"voice\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/channel/batch/tag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[1,2],\"tag\":null}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/channel/tag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":3,\"tag\":\"voice\"}"))
                .andExpect(status().isOk());

        verify(commandService).updateChannelsStatusByTag("voice", true);
        verify(commandService).updateChannelsStatusByTag("voice", false);
        verify(commandService).updateChannelsTag(java.util.List.of(1, 2), null);
        verify(commandService).updateChannelsTag(java.util.List.of(3), "voice");
    }

    @Test
    void shouldAcceptFrontendTagModelRoute() throws Exception {
        ChannelCommandService commandService = mock(ChannelCommandService.class);
        ChannelQueryService queryService = mock(ChannelQueryService.class);
        when(queryService.getTagModels("voice")).thenReturn("gpt-4o,whisper-1");
        MockMvc mockMvc = mockMvc(commandService, queryService);

        mockMvc.perform(get("/api/channel/tag/models").param("tag", "voice"))
                .andExpect(status().isOk());

        verify(queryService).getTagModels("voice");
    }

    @Test
    void shouldAcceptFrontendCopyAndAbilityRepairRoutes() throws Exception {
        ChannelCommandService commandService = mock(ChannelCommandService.class);
        when(commandService.copyChannel(7, " backup", false)).thenReturn(8);
        when(commandService.repairAllChannelAbilities()).thenReturn(new ChannelAbilityRepairResult(2, 0));
        MockMvc mockMvc = mockMvc(commandService);

        mockMvc.perform(post("/api/channel/copy/7")
                        .param("suffix", " backup")
                        .param("reset_balance", "false"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/channel/fix"))
                .andExpect(status().isOk());

        verify(commandService).copyChannel(7, " backup", false);
        verify(commandService).repairAllChannelAbilities();
    }

    @Test
    void shouldAcceptFrontendMultiKeyManageRoute() throws Exception {
        ChannelKeyRuntimeService keyRuntimeService = mock(ChannelKeyRuntimeService.class);
        when(keyRuntimeService.manage(7, "get_key_status", null, 1, 50, null))
                .thenReturn(ChannelMultiKeyManageResult.success(
                        new ChannelMultiKeyStatusPage(java.util.List.of(), 0, 1, 50, 1, 0, 0, 0)));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), mock(ChannelQueryService.class), keyRuntimeService);

        mockMvc.perform(post("/api/channel/multi_key/manage")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel_id\":7,\"action\":\"get_key_status\",\"page\":1,\"page_size\":50}"))
                .andExpect(status().isOk());

        verify(keyRuntimeService).manage(7, "get_key_status", null, 1, 50, null);
    }

    @Test
    void shouldReturnGoCompatibleBalanceResponses() throws Exception {
        ChannelBalanceService balanceService = mock(ChannelBalanceService.class);
        when(balanceService.refreshChannel(7)).thenReturn(ChannelBalanceResult.success(BigDecimal.valueOf(12.5)));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), mock(ChannelQueryService.class),
                mock(ChannelKeyRuntimeService.class), balanceService);

        mockMvc.perform(get("/api/channel/update_balance/7"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/channel/update_balance"))
                .andExpect(status().isOk());

        verify(balanceService).refreshChannel(7);
        verify(balanceService).refreshAllChannels();
    }

    @Test
    void shouldDeleteDisabledChannelsThroughExistingCleanupRoute() throws Exception {
        ChannelCommandService commandService = mock(ChannelCommandService.class);
        when(commandService.deleteDisabledChannels()).thenReturn(3);
        MockMvc mockMvc = mockMvc(commandService);

        mockMvc.perform(delete("/api/channel/disabled"))
                .andExpect(status().isOk());

        verify(commandService).deleteDisabledChannels();
    }

    @Test
    void shouldAcceptCodexUsageManagementRoutes() throws Exception {
        CodexChannelService codexChannelService = mock(CodexChannelService.class);
        when(codexChannelService.refreshCredential(7))
                .thenReturn(CodexChannelResult.success(java.util.Map.of("channel_id", 7)));
        when(codexChannelService.manageUsage(7, CodexWhamOperation.USAGE))
                .thenReturn(CodexChannelResult.upstream(200, java.util.Map.of("email", "user@example.com")));
        when(codexChannelService.manageUsage(7, CodexWhamOperation.RESET_CREDITS))
                .thenReturn(CodexChannelResult.upstream(200, java.util.Map.of("available_count", 1)));
        when(codexChannelService.manageUsage(7, CodexWhamOperation.RESET_USAGE))
                .thenReturn(CodexChannelResult.upstream(200, java.util.Map.of("windows_reset", 2)));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), mock(ChannelQueryService.class),
                mock(ChannelKeyRuntimeService.class), mock(ChannelBalanceService.class), codexChannelService);

        mockMvc.perform(post("/api/channel/7/codex/refresh"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/channel/7/codex/usage"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/channel/7/codex/usage/reset-credits"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/channel/7/codex/usage/reset"))
                .andExpect(status().isOk());

        verify(codexChannelService).refreshCredential(7);
        verify(codexChannelService).manageUsage(7, CodexWhamOperation.USAGE);
        verify(codexChannelService).manageUsage(7, CodexWhamOperation.RESET_CREDITS);
        verify(codexChannelService).manageUsage(7, CodexWhamOperation.RESET_USAGE);
    }

    @Test
    void shouldAcceptOllamaManagementRoutes() throws Exception {
        OllamaChannelService ollamaChannelService = mock(OllamaChannelService.class);
        when(ollamaChannelService.pullModel(org.mockito.ArgumentMatchers.any()))
                .thenReturn(OllamaChannelResult.success("channel.ollama_pull_success", java.util.Map.of("Model", "llama3")));
        when(ollamaChannelService.deleteModel(org.mockito.ArgumentMatchers.any()))
                .thenReturn(OllamaChannelResult.success("channel.ollama_delete_success", java.util.Map.of("Model", "llama3")));
        when(ollamaChannelService.fetchVersion(7)).thenReturn(OllamaChannelResult.versionSuccess("0.1.48"));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), mock(ChannelQueryService.class),
                mock(ChannelKeyRuntimeService.class), mock(ChannelBalanceService.class), mock(CodexChannelService.class),
                ollamaChannelService);

        mockMvc.perform(post("/api/channel/ollama/pull")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel_id\":7,\"model_name\":\"llama3\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/channel/ollama/delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel_id\":7,\"model_name\":\"llama3\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/channel/ollama/version/7"))
                .andExpect(status().isOk());

        verify(ollamaChannelService).pullModel(org.mockito.ArgumentMatchers.any());
        verify(ollamaChannelService).deleteModel(org.mockito.ArgumentMatchers.any());
        verify(ollamaChannelService).fetchVersion(7);
    }

    @Test
    void shouldStreamOllamaPullCompletionInGoSseFormat() throws Exception {
        OllamaChannelService ollamaChannelService = mock(OllamaChannelService.class);
        when(ollamaChannelService.validateModelOperation(org.mockito.ArgumentMatchers.any()))
                .thenReturn(OllamaChannelResult.success(null, java.util.Map.of()));
        when(ollamaChannelService.pullModelStream(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(OllamaChannelResult.success("channel.ollama_pull_success", java.util.Map.of("Model", "llama3")));
        MockMvc mockMvc = mockMvc(mock(ChannelCommandService.class), mock(ChannelQueryService.class),
                mock(ChannelKeyRuntimeService.class), mock(ChannelBalanceService.class), mock(CodexChannelService.class),
                ollamaChannelService);

        MvcResult result = mockMvc.perform(post("/api/channel/ollama/pull/stream")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"channel_id\":7,\"model_name\":\"llama3\"}"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(result))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data: [DONE]")));
        verify(ollamaChannelService).pullModelStream(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private MockMvc mockMvc(ChannelCommandService commandService) {
        return mockMvc(commandService, mock(ChannelQueryService.class));
    }

    private MockMvc mockMvc(ChannelCommandService commandService, ChannelQueryService queryService) {
        return mockMvc(commandService, queryService, mock(ChannelKeyRuntimeService.class));
    }

    private MockMvc mockMvc(ChannelCommandService commandService,
                            ChannelQueryService queryService,
                            ChannelKeyRuntimeService keyRuntimeService) {
        return mockMvc(commandService, queryService, keyRuntimeService, mock(ChannelBalanceService.class));
    }

    private MockMvc mockMvc(ChannelCommandService commandService,
                            ChannelQueryService queryService,
                            ChannelKeyRuntimeService keyRuntimeService,
                            ChannelBalanceService balanceService) {
        return mockMvc(commandService, queryService, keyRuntimeService, balanceService, mock(CodexChannelService.class));
    }

    private MockMvc mockMvc(ChannelCommandService commandService,
                            ChannelQueryService queryService,
                            ChannelKeyRuntimeService keyRuntimeService,
                            ChannelBalanceService balanceService,
                            CodexChannelService codexChannelService) {
        return mockMvc(commandService, queryService, keyRuntimeService, balanceService, codexChannelService,
                mock(OllamaChannelService.class));
    }

    private MockMvc mockMvc(ChannelCommandService commandService,
                            ChannelQueryService queryService,
                            ChannelKeyRuntimeService keyRuntimeService,
                            ChannelBalanceService balanceService,
                            CodexChannelService codexChannelService,
                            OllamaChannelService ollamaChannelService) {
        MetadataPageResult<?> pageResult = mock(MetadataPageResult.class);
        when(queryService.listChannels(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn((MetadataPageResult) pageResult);
        when(queryService.getTypeCounts()).thenReturn(java.util.Map.of());
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(i18nService.translate(org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyMap()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ChannelTestService channelTestService = mock(ChannelTestService.class);
        SystemTaskService systemTaskService = mock(SystemTaskService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelUpdateService upstreamModelUpdateService = mock(ChannelUpstreamModelUpdateService.class);
        return MockMvcBuilders.standaloneSetup(new ChannelController(
                queryService,
                mock(ChannelKeyQueryService.class),
                commandService,
                mock(RetryDecisionService.class),
                mock(ChannelModelFetchService.class),
                keyRuntimeService,
                mock(AuthzService.class)
        ), new ChannelExternalOperationsController(
                balanceService,
                codexChannelService,
                ollamaChannelService,
                i18nService
        ), new ChannelRuntimeOperationsController(
                channelTestService,
                systemTaskService,
                channelRepository,
                upstreamModelUpdateService,
                i18nService
        )).build();
    }

    private MockMvc mockMvc(ChannelCommandService commandService,
                            ChannelTestService channelTestService) {
        ChannelQueryService queryService = mock(ChannelQueryService.class);
        MetadataPageResult<?> pageResult = mock(MetadataPageResult.class);
        when(queryService.listChannels(org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyInt()))
                .thenReturn((MetadataPageResult) pageResult);
        when(queryService.getTypeCounts()).thenReturn(java.util.Map.of());
        I18nService i18nService = mock(I18nService.class);
        when(i18nService.translate(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ChannelBalanceService balanceService = mock(ChannelBalanceService.class);
        CodexChannelService codexChannelService = mock(CodexChannelService.class);
        OllamaChannelService ollamaChannelService = mock(OllamaChannelService.class);
        SystemTaskService systemTaskService = mock(SystemTaskService.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        ChannelUpstreamModelUpdateService upstreamModelUpdateService = mock(ChannelUpstreamModelUpdateService.class);
        return MockMvcBuilders.standaloneSetup(new ChannelController(
                queryService,
                mock(ChannelKeyQueryService.class),
                commandService,
                mock(RetryDecisionService.class),
                mock(ChannelModelFetchService.class),
                mock(ChannelKeyRuntimeService.class),
                mock(AuthzService.class)
        ), new ChannelExternalOperationsController(
                balanceService,
                codexChannelService,
                ollamaChannelService,
                i18nService
        ), new ChannelRuntimeOperationsController(
                channelTestService,
                systemTaskService,
                channelRepository,
                upstreamModelUpdateService,
                i18nService
        )).build();
    }
}
