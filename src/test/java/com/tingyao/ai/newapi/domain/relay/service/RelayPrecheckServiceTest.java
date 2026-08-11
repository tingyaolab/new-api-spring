package com.tingyao.ai.newapi.domain.relay.service;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.relay.common.ValidatedRelayChatRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatCompletionRequest;
import com.tingyao.ai.newapi.web.dto.relay.RelayChatMessage;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RelayPrecheckServiceTest {

    private final OptionService optionService = mock(OptionService.class);
    private final RelayPrecheckService relayPrecheckService = new RelayPrecheckService(optionService);

    @Test
    void checkBeforeRelayRejectsDefaultSensitiveWord() {
        mockDefaultOptions();
        ValidatedRelayChatRequest request = validatedRequest(textMessage("please use TEST_SENSITIVE"));

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words")
                .satisfies(exception -> assertThat(((BusinessException) exception).getErrorCode())
                        .isEqualTo(ErrorCode.FORBIDDEN));
    }

    @Test
    void checkBeforeRelayRejectsTextPartInArrayContent() {
        mockDefaultOptions();
        ValidatedRelayChatRequest request = validatedRequest(arrayTextMessage("custom_bad_word"));
        when(optionService.getValue("SensitiveWords")).thenReturn(Optional.of("custom_bad_word"));

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), request))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words");
    }

    @Test
    void checkBeforeRelaySkipsWhenSensitiveCheckDisabled() {
        mockDefaultOptions();
        when(optionService.getValue("CheckSensitiveEnabled")).thenReturn(Optional.of("false"));
        ValidatedRelayChatRequest request = validatedRequest(textMessage("test_sensitive"));

        relayPrecheckService.checkBeforeRelay(tokenContext(), request);
    }

    @Test
    void checkBeforeRelayRejectsCompletionsPrompt() {
        mockDefaultOptions();
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-3.5-turbo-instruct");
        request.setPrompt(TextNode.valueOf("contains test_sensitive value"));
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(request, null, new byte[0]);

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), validatedRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words");
    }

    @Test
    void checkBeforeRelayReadsEmbeddingArrayInputFromNativeRequest() {
        mockDefaultOptions();
        ObjectNode rootNode = JsonNodeFactory.instance.objectNode();
        rootNode.put("model", "text-embedding-3-small");
        ArrayNode input = rootNode.putArray("input");
        input.add("safe");
        input.add("contains test_sensitive");
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel("text-embedding-3-small");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/embeddings");

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), validatedRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words");
    }

    @Test
    void checkBeforeRelayReadsRerankQueryAndDocumentsFromNativeRequest() {
        mockDefaultOptions();
        ObjectNode rootNode = JsonNodeFactory.instance.objectNode();
        rootNode.put("model", "rerank-v3");
        rootNode.put("query", "safe query");
        ArrayNode documents = rootNode.putArray("documents");
        documents.add("contains test_sensitive");
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel("rerank-v3");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/rerank");

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), validatedRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words");
    }

    @Test
    void checkBeforeRelayReadsResponsesInstructionsAndNestedInput() {
        mockDefaultOptions();
        ObjectNode rootNode = JsonNodeFactory.instance.objectNode();
        rootNode.put("model", "gpt-4o");
        rootNode.put("instructions", "contains test_sensitive");
        ArrayNode input = rootNode.putArray("input");
        ObjectNode item = input.addObject();
        ArrayNode content = item.putArray("content");
        content.addObject().put("type", "input_text").put("text", "safe");
        RelayChatCompletionRequest contextRequest = new RelayChatCompletionRequest();
        contextRequest.setModel("gpt-4o");
        ValidatedRelayChatRequest validatedRequest = new ValidatedRelayChatRequest(
                contextRequest, rootNode, new byte[0], "/v1/responses");

        assertThatThrownBy(() -> relayPrecheckService.checkBeforeRelay(tokenContext(), validatedRequest))
                .isInstanceOf(BusinessException.class)
                .hasMessage("Request contains sensitive words");
    }

    private void mockDefaultOptions() {
        when(optionService.getValue(anyString())).thenReturn(Optional.empty());
    }

    private ValidatedRelayChatRequest validatedRequest(RelayChatMessage message) {
        RelayChatCompletionRequest request = new RelayChatCompletionRequest();
        request.setModel("gpt-4o");
        request.setMessages(List.of(message));
        return new ValidatedRelayChatRequest(request, null, new byte[0]);
    }

    private RelayChatMessage textMessage(String content) {
        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        message.setContent(TextNode.valueOf(content));
        return message;
    }

    private RelayChatMessage arrayTextMessage(String content) {
        ObjectNode textPart = JsonNodeFactory.instance.objectNode();
        textPart.put("type", "text");
        textPart.put("text", content);

        ObjectNode imagePart = JsonNodeFactory.instance.objectNode();
        imagePart.put("type", "image_url");
        imagePart.put("image_url", "https://example.com/image.png");

        ArrayNode contentArray = JsonNodeFactory.instance.arrayNode();
        contentArray.add(imagePart);
        contentArray.add(textPart);

        RelayChatMessage message = new RelayChatMessage();
        message.setRole("user");
        message.setContent(contentArray);
        return message;
    }

    private TokenContext tokenContext() {
        return new TokenContext(10, 1, "token", 1000, 0, false, false, null, "default", false, null, -1L, false);
    }
}
