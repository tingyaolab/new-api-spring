package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.context.TokenContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.query.protocol.RelayModelProtocolService;
import com.tingyao.ai.newapi.web.dto.relay.GeminiModelListView;
import com.tingyao.ai.newapi.web.dto.relay.model.OpenAiModelListView;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RelayModelController {

    private final RelayModelProtocolService relayModelProtocolService;

    public RelayModelController(RelayModelProtocolService relayModelProtocolService) {
        this.relayModelProtocolService = relayModelProtocolService;
    }

    @GetMapping("/v1/models")
    public Object listModels(@RequestHeader(name = "x-api-key", required = false) String apiKey,
                             @RequestHeader(name = "anthropic-version", required = false) String anthropicVersion) {
        TokenContext tokenContext = requireTokenContext();
        if (isAnthropicRequest(apiKey, anthropicVersion)) {
            return relayModelProtocolService.listAnthropicModels(tokenContext);
        }
        return relayModelProtocolService.listOpenAiModels(tokenContext);
    }

    @GetMapping("/v1beta/models")
    public GeminiModelListView listGeminiModels() {
        return relayModelProtocolService.listGeminiModels(requireTokenContext());
    }

    @GetMapping("/v1beta/openai/models")
    public OpenAiModelListView listGeminiOpenAiModels() {
        return relayModelProtocolService.listOpenAiModels(requireTokenContext());
    }

    @GetMapping("/v1/models/{model}")
    public Object getModel(@PathVariable("model") String model,
                           @RequestHeader(name = "x-api-key", required = false) String apiKey,
                           @RequestHeader(name = "anthropic-version", required = false) String anthropicVersion) {
        requireTokenContext();
        if (isAnthropicRequest(apiKey, anthropicVersion)) {
            return relayModelProtocolService.retrieveAnthropicModel(model);
        }
        return relayModelProtocolService.retrieveOpenAiModel(model);
    }

    private boolean isAnthropicRequest(String apiKey, String anthropicVersion) {
        return apiKey != null && !apiKey.isBlank()
                && anthropicVersion != null && !anthropicVersion.isBlank();
    }

    private TokenContext requireTokenContext() {
        TokenContext tokenContext = TokenContextHolder.get();
        if (tokenContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Token authentication required");
        }
        return tokenContext;
    }
}
