package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.bootstrap.config.JacksonConfig;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.domain.relay.query.protocol.RelayModelProtocolService;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelListView;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelView;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelListView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelErrorDetailView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelErrorView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelListView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RelayModelControllerHttpTest {

    private final RelayModelProtocolService protocolService = mock(RelayModelProtocolService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        RelayModelController controller = new RelayModelController(protocolService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setMessageConverters(new MappingJackson2HttpMessageConverter(new JacksonConfig().objectMapper()))
                .build();
        TokenContextHolder.set(tokenContext());
    }

    @AfterEach
    void clearTokenContext() {
        TokenContextHolder.clear();
    }

    @Test
    void returnsOpenAiListByDefault() throws Exception {
        when(protocolService.listOpenAiModels(any())).thenReturn(new OpenAiModelListView(
                "list",
                true,
                List.of(openAiModel("gpt-4o"))
        ));

        mockMvc.perform(get("/v1/models").header("Authorization", "Bearer test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.object").value("list"))
                .andExpect(jsonPath("$.data[0].id").value("gpt-4o"));
    }

    @Test
    void returnsAnthropicListOnlyWhenBothHeadersExist() throws Exception {
        AnthropicModelView model = new AnthropicModelView(
                "claude-opus-4-20250514",
                "2021-07-20T10:40:00Z",
                "claude-opus-4-20250514",
                "model"
        );
        when(protocolService.listAnthropicModels(any())).thenReturn(new AnthropicModelListView(
                List.of(model), model.getId(), false, model.getId()
        ));

        mockMvc.perform(get("/v1/models")
                        .header("x-api-key", "test-key")
                        .header("anthropic-version", "2023-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].display_name").value(model.getId()))
                .andExpect(jsonPath("$.data[0].created_at").value("2021-07-20T10:40:00Z"))
                .andExpect(jsonPath("$.first_id").value(model.getId()))
                .andExpect(jsonPath("$.has_more").value(false));
    }

    @Test
    void keepsGeminiAndOpenAiCompatibilityPathsDistinct() throws Exception {
        when(protocolService.listGeminiModels(any())).thenReturn(new GeminiModelListView(
                List.of(new GeminiModelView("gemini-2.0-flash", "gemini-2.0-flash")),
                null
        ));
        when(protocolService.listOpenAiModels(any())).thenReturn(new OpenAiModelListView(
                "list", true, List.of(openAiModel("gemini-2.0-flash"))
        ));

        mockMvc.perform(get("/v1beta/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.models[0].name").value("gemini-2.0-flash"))
                .andExpect(jsonPath("$.models[0].displayName").value("gemini-2.0-flash"))
                .andExpect(jsonPath("$.nextPageToken").doesNotExist());
        mockMvc.perform(get("/v1beta/openai/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data[0].id").value("gemini-2.0-flash"));
    }

    @Test
    void returnsAnthropicSingleModelAndOpenAiNotFoundBody() throws Exception {
        AnthropicModelView anthropicModel = new AnthropicModelView(
                "claude-opus-4-20250514",
                "2021-07-20T10:40:00Z",
                "claude-opus-4-20250514",
                "model"
        );
        when(protocolService.retrieveAnthropicModel("claude-opus-4-20250514")).thenReturn(anthropicModel);
        when(protocolService.retrieveOpenAiModel("unknown-model")).thenReturn(new OpenAiModelErrorView(
                new OpenAiModelErrorDetailView(
                        "The model 'unknown-model' does not exist",
                        "invalid_request_error",
                        "model",
                        "model_not_found"
                )
        ));

        mockMvc.perform(get("/v1/models/claude-opus-4-20250514")
                        .header("x-api-key", "test-key")
                        .header("anthropic-version", "2023-06-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.display_name").value("claude-opus-4-20250514"));
        mockMvc.perform(get("/v1/models/unknown-model"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.error.type").value("invalid_request_error"))
                .andExpect(jsonPath("$.error.param").value("model"))
                .andExpect(jsonPath("$.error.code").value("model_not_found"));
    }

    private OpenAiModelView openAiModel(String modelName) {
        return new OpenAiModelView(modelName, "model", 1_626_777_600L, "custom", List.of());
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "model-token", 1000, 0,
                false, false, "", "default", false, null, -1L, false);
    }
}
