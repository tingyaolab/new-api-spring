package com.tingyao.ai.newapi.domain.relay.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayUsageSnapshot;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** 按渠道协议提取图片数量与计费用量。 */
@Component
public class ImageRelayUsageExtractor {

    private static final int TOKENS_PER_IMAGE = 258;

    private final ObjectMapper objectMapper;

    public ImageRelayUsageExtractor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ImageRelayUsageSnapshot extract(ImageRelayContext imageRelayContext,
                                           RelayHttpResponse relayHttpResponse) {
        try {
            JsonNode rootNode = objectMapper.readTree(relayHttpResponse.getUsageBody());
            if (rootNode == null || !rootNode.isObject()) {
                throw invalidResponse();
            }
            int imageCount = rootNode.path("data").isArray() ? rootNode.path("data").size() : 0;
            Integer channelType = imageRelayContext.getSelectedChannel().getType();
            if (Integer.valueOf(ChannelConstants.TYPE_ALI).equals(channelType)) {
                return extractMinimumUsage(resolveAliImageCount(rootNode, imageCount));
            }
            if (Integer.valueOf(ChannelConstants.TYPE_REPLICATE).equals(channelType)) {
                return extractMinimumUsage(imageCount);
            }
            if (Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)
                    || Integer.valueOf(ChannelConstants.TYPE_AZURE).equals(channelType)
                    || Integer.valueOf(ChannelConstants.TYPE_VOLC_ENGINE).equals(channelType)) {
                return extractOpenAiUsage(rootNode, imageCount);
            }
            return extractVertexUsage(imageCount);
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw invalidResponse();
        }
    }

    private ImageRelayUsageSnapshot extractVertexUsage(int imageCount) {
        // RAI 过滤后的实际图片数决定 Imagen 的 258 token 用量。
        int promptTokens = Math.max(imageCount * TOKENS_PER_IMAGE, 1);
        return new ImageRelayUsageSnapshot(
                imageCount, new RelayUsageSnapshot(promptTokens, 0, promptTokens)
        );
    }

    private ImageRelayUsageSnapshot extractMinimumUsage(int imageCount) {
        return new ImageRelayUsageSnapshot(imageCount, new RelayUsageSnapshot(1, 0, 1));
    }

    private int resolveAliImageCount(JsonNode rootNode, int responseImageCount) {
        // Go 优先使用 DashScope usage.image_count 修正固定价格倍率。
        int usageImageCount = readInt(rootNode.path("metadata").path("usage"), "image_count");
        return usageImageCount > 0 ? usageImageCount : responseImageCount;
    }

    private ImageRelayUsageSnapshot extractOpenAiUsage(JsonNode rootNode, int imageCount) {
        JsonNode errorNode = rootNode.path("error");
        if (errorNode.isObject() && !errorNode.path("type").asText("").isBlank()) {
            throw invalidResponse();
        }
        JsonNode usageNode = rootNode.path("usage");
        JsonNode inputDetailsNode = usageNode.path("input_tokens_details");
        int promptTokens = firstNonZero(readInt(usageNode, "input_tokens"), readInt(usageNode, "prompt_tokens"));
        int completionTokens = firstNonZero(
                readInt(usageNode, "output_tokens"), readInt(usageNode, "completion_tokens")
        );
        int totalTokens = readInt(usageNode, "total_tokens");
        if (totalTokens == 0) {
            totalTokens = promptTokens + completionTokens;
        }
        // Go 成功图片请求会将 total 和 prompt 的零值分别兜底为 1。
        totalTokens = Math.max(totalTokens, 1);
        promptTokens = Math.max(promptTokens, 1);
        int cacheCreationTokens = Math.max(
                readInt(inputDetailsNode, "cached_creation_tokens"),
                readInt(inputDetailsNode, "cache_write_tokens")
        );
        RelayUsageSnapshot tokenUsage = new RelayUsageSnapshot(
                promptTokens,
                completionTokens,
                totalTokens,
                readInt(inputDetailsNode, "cached_tokens"),
                Math.max(cacheCreationTokens, 0),
                0,
                0,
                readInt(inputDetailsNode, "image_tokens"),
                0,
                readInt(inputDetailsNode, "audio_tokens"),
                0,
                "openai",
                readDecimal(usageNode, "cost")
        );
        return new ImageRelayUsageSnapshot(imageCount, tokenUsage);
    }

    private int firstNonZero(int primary, int fallback) {
        return primary == 0 ? fallback : primary;
    }

    private int readInt(JsonNode node, String fieldName) {
        JsonNode valueNode = node == null ? null : node.get(fieldName);
        return valueNode != null && valueNode.canConvertToInt() ? valueNode.intValue() : 0;
    }

    private BigDecimal readDecimal(JsonNode node, String fieldName) {
        JsonNode valueNode = node == null ? null : node.get(fieldName);
        return valueNode != null && valueNode.isNumber() ? valueNode.decimalValue() : null;
    }

    private I18nBusinessException invalidResponse() {
        return new I18nBusinessException(ErrorCode.BAD_GATEWAY, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
