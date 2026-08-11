package com.tingyao.ai.newapi.domain.relay.responses;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.channel.codex.CodexResponsesAdapter;
import com.tingyao.ai.newapi.domain.relay.channel.openai.OpenAiCompatibleAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.responses.model.ValidatedResponsesCompactionRequest;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.List;
import org.springframework.stereotype.Service;

/** 仅向 OpenAI-compatible 与 Codex 发送 Compact 协议允许的字段。 */
@Service
public class ResponsesCompactionRelayAdapter {

    private static final List<String> FORWARDED_FIELDS = List.of(
            "model", "input", "instructions", "previous_response_id", "parallel_tool_calls",
            "service_tier", "prompt_cache_key", "prompt_cache_options", "prompt_cache_retention"
    );

    private final ObjectMapper objectMapper;
    private final OpenAiCompatibleAdapter openAiCompatibleAdapter;
    private final CodexResponsesAdapter codexResponsesAdapter;

    public ResponsesCompactionRelayAdapter(ObjectMapper objectMapper, OpenAiCompatibleAdapter openAiCompatibleAdapter,
                                           CodexResponsesAdapter codexResponsesAdapter) {
        this.objectMapper = objectMapper;
        this.openAiCompatibleAdapter = openAiCompatibleAdapter;
        this.codexResponsesAdapter = codexResponsesAdapter;
    }

    public RelayHttpResponse invoke(RelayContext relayContext, ValidatedResponsesCompactionRequest request) {
        ObjectNode compactRequest = filterRequest(request.getRootNode());
        int channelType = relayContext.getSelectedChannel().getType();
        if (channelType == ChannelConstants.TYPE_OPENAI) {
            return openAiCompatibleAdapter.invoke(relayContext, compactRequest);
        }
        if (channelType == ChannelConstants.TYPE_CODEX) {
            return codexResponsesAdapter.invokeCompact(relayContext, compactRequest);
        }
        throw new I18nBusinessException(ErrorCode.NOT_IMPLEMENTED, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }

    private ObjectNode filterRequest(JsonNode rootNode) {
        ObjectNode compactRequest = objectMapper.createObjectNode();
        for (String field : FORWARDED_FIELDS) {
            JsonNode value = rootNode.get(field);
            if (value != null) {
                compactRequest.set(field, value.deepCopy());
            }
        }
        return compactRequest;
    }
}
