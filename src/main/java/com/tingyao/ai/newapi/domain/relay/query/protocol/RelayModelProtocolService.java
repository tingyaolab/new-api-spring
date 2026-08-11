package com.tingyao.ai.newapi.domain.relay.query.protocol;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.query.RelayModelQueryService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelListView;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelView;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelListView;
import com.tingyao.ai.newapi.web.dto.relay.model.AnthropicModelView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelErrorDetailView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelErrorView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelListView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** 将统一模型查询结果转换为各 SDK 协议响应。 */
@Service
public class RelayModelProtocolService {

    private static final String LIST_OBJECT = "list";
    private static final String MODEL_OBJECT = "model";
    private static final long MODEL_CREATED = 1_626_777_600L;
    private static final String MODEL_CREATED_AT = Instant.ofEpochSecond(MODEL_CREATED).toString();
    private static final String CUSTOM_OWNER = "custom";
    private static final String INVALID_REQUEST_ERROR = "invalid_request_error";
    private static final String MODEL_PARAM = "model";
    private static final String MODEL_NOT_FOUND = "model_not_found";

    private final RelayModelQueryService relayModelQueryService;
    private final PredefinedModelCatalog predefinedModelCatalog;
    private final I18nService i18nService;

    public RelayModelProtocolService(RelayModelQueryService relayModelQueryService,
                                     PredefinedModelCatalog predefinedModelCatalog,
                                     I18nService i18nService) {
        this.relayModelQueryService = relayModelQueryService;
        this.predefinedModelCatalog = predefinedModelCatalog;
        this.i18nService = i18nService;
    }

    public OpenAiModelListView listOpenAiModels(TokenContext tokenContext) {
        return new OpenAiModelListView(LIST_OBJECT, true, relayModelQueryService.listModelViews(tokenContext));
    }

    public AnthropicModelListView listAnthropicModels(TokenContext tokenContext) {
        List<AnthropicModelView> models = relayModelQueryService.listModelViews(tokenContext).stream()
                .map(this::toAnthropicModel)
                .toList();
        String firstId = models.isEmpty() ? null : models.getFirst().getId();
        String lastId = models.isEmpty() ? null : models.getLast().getId();
        return new AnthropicModelListView(models, firstId, false, lastId);
    }

    public GeminiModelListView listGeminiModels(TokenContext tokenContext) {
        List<GeminiModelView> models = relayModelQueryService.listModelViews(tokenContext).stream()
                .map(model -> new GeminiModelView(model.getId(), model.getId()))
                .toList();
        return new GeminiModelListView(models, null);
    }

    public Object retrieveOpenAiModel(String modelName) {
        String normalizedModelName = normalizeModelName(modelName);
        if (!predefinedModelCatalog.contains(normalizedModelName)) {
            return modelNotFound(normalizedModelName);
        }
        String owner = predefinedModelCatalog.ownerOf(normalizedModelName);
        if (owner == null || owner.isBlank()) {
            owner = CUSTOM_OWNER;
        }
        return new OpenAiModelView(normalizedModelName, MODEL_OBJECT, MODEL_CREATED, owner, null);
    }

    public Object retrieveAnthropicModel(String modelName) {
        String normalizedModelName = normalizeModelName(modelName);
        if (!predefinedModelCatalog.contains(normalizedModelName)) {
            return modelNotFound(normalizedModelName);
        }
        return new AnthropicModelView(normalizedModelName, MODEL_CREATED_AT, normalizedModelName, MODEL_OBJECT);
    }

    private AnthropicModelView toAnthropicModel(OpenAiModelView model) {
        return new AnthropicModelView(model.getId(), MODEL_CREATED_AT, model.getId(), MODEL_OBJECT);
    }

    private OpenAiModelErrorView modelNotFound(String modelName) {
        String message = i18nService.translate(I18nMessageKeys.MODEL_NOT_EXISTS, Map.of("Model", modelName));
        return new OpenAiModelErrorView(new OpenAiModelErrorDetailView(
                message,
                INVALID_REQUEST_ERROR,
                MODEL_PARAM,
                MODEL_NOT_FOUND
        ));
    }

    private String normalizeModelName(String modelName) {
        return modelName == null ? "" : modelName.trim();
    }
}
