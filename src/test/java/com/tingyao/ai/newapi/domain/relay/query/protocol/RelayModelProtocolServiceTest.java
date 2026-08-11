package com.tingyao.ai.newapi.domain.relay.query.protocol;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.query.RelayModelQueryService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelListView;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelListView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelErrorView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelListView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RelayModelProtocolServiceTest {

    private final RelayModelQueryService queryService = mock(RelayModelQueryService.class);
    private final PredefinedModelCatalog predefinedModelCatalog = mock(PredefinedModelCatalog.class);
    private final I18nService i18nService = mock(I18nService.class);
    private final RelayModelProtocolService protocolService = new RelayModelProtocolService(
            queryService,
            predefinedModelCatalog,
            i18nService
    );

    @Test
    void buildsOpenAiAndGeminiListsFromSameQueryResult() {
        when(queryService.listModelViews(any(TokenContext.class))).thenReturn(List.of(openAiModel("gpt-4o")));

        OpenAiModelListView openAiResponse = protocolService.listOpenAiModels(tokenContext());
        GeminiModelListView geminiResponse = protocolService.listGeminiModels(tokenContext());

        assertThat(openAiResponse.isSuccess()).isTrue();
        assertThat(openAiResponse.getObject()).isEqualTo("list");
        assertThat(openAiResponse.getData()).extracting(OpenAiModelView::getId).containsExactly("gpt-4o");
        assertThat(geminiResponse.getNextPageToken()).isNull();
        assertThat(geminiResponse.getModels().getFirst().getName()).isEqualTo("gpt-4o");
        assertThat(geminiResponse.getModels().getFirst().getDisplayName()).isEqualTo("gpt-4o");
    }

    @Test
    void buildsAnthropicListWithStableTimestampAndPaginationIds() {
        when(queryService.listModelViews(any(TokenContext.class))).thenReturn(List.of(
                openAiModel("claude-opus-4-20250514"),
                openAiModel("claude-sonnet-4-20250514")
        ));

        AnthropicModelListView response = protocolService.listAnthropicModels(tokenContext());

        assertThat(response.getFirstId()).isEqualTo("claude-opus-4-20250514");
        assertThat(response.getLastId()).isEqualTo("claude-sonnet-4-20250514");
        assertThat(response.isHasMore()).isFalse();
        assertThat(response.getData()).extracting(AnthropicModelView::getCreatedAt)
                .containsOnly("2021-07-20T10:40:00Z");
    }

    @Test
    void returnsSafeAnthropicPaginationForEmptyList() {
        when(queryService.listModelViews(any(TokenContext.class))).thenReturn(List.of());

        AnthropicModelListView response = protocolService.listAnthropicModels(tokenContext());

        assertThat(response.getData()).isEmpty();
        assertThat(response.getFirstId()).isNull();
        assertThat(response.getLastId()).isNull();
        assertThat(response.isHasMore()).isFalse();
    }

    @Test
    void retrievesPredefinedModelInOpenAiAndAnthropicShapes() {
        when(predefinedModelCatalog.contains("gpt-4o")).thenReturn(true);
        when(predefinedModelCatalog.ownerOf("gpt-4o")).thenReturn("openai");

        Object openAiResponse = protocolService.retrieveOpenAiModel(" gpt-4o ");
        Object anthropicResponse = protocolService.retrieveAnthropicModel("gpt-4o");

        assertThat(openAiResponse).isInstanceOf(OpenAiModelView.class);
        assertThat(((OpenAiModelView) openAiResponse).getId()).isEqualTo("gpt-4o");
        assertThat(((OpenAiModelView) openAiResponse).getOwnedBy()).isEqualTo("openai");
        assertThat(anthropicResponse).isInstanceOf(AnthropicModelView.class);
        assertThat(((AnthropicModelView) anthropicResponse).getCreatedAt())
                .isEqualTo("2021-07-20T10:40:00Z");
    }

    @Test
    void returnsOpenAiErrorBodyWhenModelDoesNotExist() {
        when(predefinedModelCatalog.contains("unknown-model")).thenReturn(false);
        when(i18nService.translate(any(), anyMap()))
                .thenReturn("The model 'unknown-model' does not exist");

        Object response = protocolService.retrieveOpenAiModel("unknown-model");

        assertThat(response).isInstanceOf(OpenAiModelErrorView.class);
        OpenAiModelErrorView errorResponse = (OpenAiModelErrorView) response;
        assertThat(errorResponse.getError().getMessage()).isEqualTo("The model 'unknown-model' does not exist");
        assertThat(errorResponse.getError().getType()).isEqualTo("invalid_request_error");
        assertThat(errorResponse.getError().getParam()).isEqualTo("model");
        assertThat(errorResponse.getError().getCode()).isEqualTo("model_not_found");
    }

    @Test
    void retrievesMiniMaxStaticModelWithAdaptorOwner() {
        when(predefinedModelCatalog.contains("MiniMax-M2.7")).thenReturn(true);
        when(predefinedModelCatalog.ownerOf("MiniMax-M2.7")).thenReturn("minimax");

        Object response = protocolService.retrieveOpenAiModel("MiniMax-M2.7");

        assertThat(response).isInstanceOf(OpenAiModelView.class);
        assertThat(((OpenAiModelView) response).getOwnedBy()).isEqualTo("minimax");
    }

    private OpenAiModelView openAiModel(String modelName) {
        return new OpenAiModelView(modelName, "model", 1_626_777_600L, "custom", List.of());
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "model-token", 1000, 0,
                false, false, "", "default", false, null, -1L, false);
    }
}
