package com.tingyao.ai.newapi.domain.relay.query.metadata;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** 复现 Go 渠道类型对应的模型 owner 与端点能力。 */
@Component
public class ChannelModelMetadataResolver {

    /** OpenAI 兼容模型端点类型。 */
    public static final String ENDPOINT_OPENAI = "openai";
    public static final String ENDPOINT_OPENAI_RESPONSE = "openai-response";
    public static final String ENDPOINT_OPENAI_RESPONSE_COMPACT = "openai-response-compact";
    public static final String ENDPOINT_ANTHROPIC = "anthropic";
    public static final String ENDPOINT_GEMINI = "gemini";
    public static final String ENDPOINT_JINA_RERANK = "jina-rerank";
    public static final String ENDPOINT_IMAGE_GENERATION = "image-generation";
    public static final String ENDPOINT_EMBEDDINGS = "embeddings";
    public static final String ENDPOINT_OPENAI_VIDEO = "openai-video";

    private static final String ADVANCED_CUSTOM_FIELD = "advanced_custom";
    private static final String ADVANCED_ROUTES_FIELD = "advanced_routes";
    private static final String MODEL_REGEX_PREFIX = "re:";

    /** 模型识别规则与 Go common/model.go 保持同序。 */
    private static final Set<String> OPENAI_RESPONSE_ONLY_MODELS = Set.of(
            "o3-pro", "o3-deep-research", "o4-mini-deep-research"
    );
    private static final List<String> IMAGE_GENERATION_MODELS = List.of(
            "dall-e-3", "dall-e-2", "gpt-image-1", "prefix:imagen-", "flux-", "flux.1-"
    );

    /** 渠道 owner 与 Go adaptor.GetChannelName 保持一致。 */
    private static final Map<Integer, String> CHANNEL_OWNER_NAMES = Map.ofEntries(
            Map.entry(0, "unknown"),
            Map.entry(ChannelConstants.TYPE_OPENAI, "openai"),
            Map.entry(2, "midjourney"),
            Map.entry(ChannelConstants.TYPE_AZURE, "azure"),
            Map.entry(ChannelConstants.TYPE_OLLAMA, "ollama"),
            Map.entry(5, "midjourneyplus"),
            Map.entry(6, "openaimax"),
            Map.entry(7, "ohmygpt"),
            Map.entry(ChannelConstants.TYPE_CUSTOM, "custom"),
            Map.entry(9, "ails"),
            Map.entry(10, "aiproxy"),
            Map.entry(11, "google palm"),
            Map.entry(12, "api2gpt"),
            Map.entry(13, "aigc2d"),
            Map.entry(ChannelConstants.TYPE_ANTHROPIC, "claude"),
            Map.entry(15, "baidu"),
            Map.entry(16, "zhipu"),
            Map.entry(ChannelConstants.TYPE_ALI, "ali"),
            Map.entry(18, "xunfei"),
            Map.entry(19, "360"),
            Map.entry(ChannelConstants.TYPE_OPEN_ROUTER, "openrouter"),
            Map.entry(21, "aiproxylibrary"),
            Map.entry(22, "fastgpt"),
            Map.entry(23, "tencent"),
            Map.entry(ChannelConstants.TYPE_GEMINI, "google gemini"),
            Map.entry(25, "moonshot"),
            Map.entry(26, "zhipu_4v"),
            Map.entry(27, "perplexity"),
            Map.entry(31, "lingyiwanwu"),
            Map.entry(ChannelConstants.TYPE_AWS, "aws"),
            Map.entry(34, "cohere"),
            Map.entry(35, "minimax"),
            Map.entry(36, "sunoapi"),
            Map.entry(37, "dify"),
            Map.entry(ChannelConstants.TYPE_JINA, "jina"),
            Map.entry(39, "cloudflare"),
            Map.entry(40, "siliconflow"),
            Map.entry(ChannelConstants.TYPE_VERTEX_AI, "vertex-ai"),
            Map.entry(42, "mistral"),
            Map.entry(43, "deepseek"),
            Map.entry(44, "mokaai"),
            Map.entry(ChannelConstants.TYPE_VOLC_ENGINE, "volcengine"),
            Map.entry(46, "volcengine"),
            Map.entry(47, "xinference"),
            Map.entry(ChannelConstants.TYPE_XAI, "xai"),
            Map.entry(49, "coze"),
            Map.entry(50, "kling"),
            Map.entry(51, "jimeng"),
            Map.entry(52, "vidu"),
            Map.entry(53, "submodel"),
            Map.entry(54, "doubaovideo"),
            Map.entry(ChannelConstants.TYPE_SORA, "sora"),
            Map.entry(ChannelConstants.TYPE_REPLICATE, "replicate"),
            Map.entry(ChannelConstants.TYPE_CODEX, "codex"),
            Map.entry(ChannelConstants.TYPE_ADVANCED_CUSTOM, "advanced_custom")
    );

    private final ObjectMapper objectMapper;

    public ChannelModelMetadataResolver(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /** 解析 Go 对外暴露的渠道 owner。 */
    public String resolveOwnerName(Integer channelType) {
        if (channelType == null) {
            return "unknown";
        }
        return CHANNEL_OWNER_NAMES.getOrDefault(channelType, "unknown");
    }

    /** 解析单个渠道对指定模型提供的端点类型。 */
    public List<String> resolveEndpointTypes(ChannelEntity channelEntity, String modelName) {
        if (channelEntity == null || channelEntity.getType() == null) {
            return List.of();
        }
        if (channelEntity.getType() == ChannelConstants.TYPE_ADVANCED_CUSTOM) {
            List<String> configuredEndpoints = resolveAdvancedCustomEndpoints(channelEntity.getSettings(), modelName);
            if (configuredEndpoints != null) {
                return configuredEndpoints;
            }
        }

        List<String> endpointTypes = resolveStandardEndpointTypes(channelEntity.getType(), modelName);
        if (isImageGenerationModel(modelName)) {
            endpointTypes.addFirst(ENDPOINT_IMAGE_GENERATION);
        }
        return endpointTypes;
    }

    private List<String> resolveStandardEndpointTypes(int channelType, String modelName) {
        // 特殊渠道优先返回原生协议，再返回兼容协议。
        if (channelType == ChannelConstants.TYPE_JINA) {
            return new ArrayList<>(List.of(ENDPOINT_JINA_RERANK));
        }
        if (channelType == ChannelConstants.TYPE_AWS || channelType == ChannelConstants.TYPE_ANTHROPIC) {
            return new ArrayList<>(List.of(ENDPOINT_ANTHROPIC, ENDPOINT_OPENAI));
        }
        if (channelType == ChannelConstants.TYPE_VERTEX_AI || channelType == ChannelConstants.TYPE_GEMINI) {
            return new ArrayList<>(List.of(ENDPOINT_GEMINI, ENDPOINT_OPENAI));
        }
        if (channelType == ChannelConstants.TYPE_OPEN_ROUTER) {
            return new ArrayList<>(List.of(ENDPOINT_OPENAI));
        }
        if (channelType == ChannelConstants.TYPE_XAI) {
            return new ArrayList<>(List.of(ENDPOINT_OPENAI, ENDPOINT_OPENAI_RESPONSE));
        }
        if (channelType == ChannelConstants.TYPE_SORA) {
            return new ArrayList<>(List.of(ENDPOINT_OPENAI_VIDEO));
        }
        String endpointType = isOpenAiResponseOnlyModel(modelName) ? ENDPOINT_OPENAI_RESPONSE : ENDPOINT_OPENAI;
        return new ArrayList<>(List.of(endpointType));
    }

    private List<String> resolveAdvancedCustomEndpoints(String settings, String modelName) {
        if (settings == null || settings.isBlank()) {
            return null;
        }
        try {
            // 高级自定义配置缺失或损坏时回退普通 OpenAI 端点。
            JsonNode advancedCustomNode = objectMapper.readTree(settings).path(ADVANCED_CUSTOM_FIELD);
            JsonNode routesNode = advancedCustomNode.path(ADVANCED_ROUTES_FIELD);
            if (!advancedCustomNode.isObject() || !routesNode.isArray()) {
                return null;
            }
            Set<String> endpointTypes = new LinkedHashSet<>();
            for (JsonNode routeNode : routesNode) {
                // 路由顺序决定端点优先级，LinkedHashSet 同时负责去重。
                if (!matchesRouteModel(routeNode.path("models"), modelName)) {
                    continue;
                }
                String endpointType = resolveAdvancedEndpointType(routeNode.path("incoming_path").asText("").trim());
                if (endpointType != null) {
                    endpointTypes.add(endpointType);
                }
            }
            return List.copyOf(endpointTypes);
        } catch (Exception exception) {
            return null;
        }
    }

    private boolean matchesRouteModel(JsonNode modelsNode, String modelName) {
        if (!modelsNode.isArray() || modelsNode.isEmpty()) {
            return true;
        }
        boolean hasModelRule = false;
        for (JsonNode modelNode : modelsNode) {
            // 空模型规则按 Go 规范化后等同于 catch-all。
            String rule = modelNode.asText("").trim();
            if (rule.isEmpty()) {
                continue;
            }
            hasModelRule = true;
            if (rule.equals(modelName)) {
                return true;
            }
            if (rule.startsWith(MODEL_REGEX_PREFIX) && matchesRegex(rule.substring(MODEL_REGEX_PREFIX.length()), modelName)) {
                return true;
            }
        }
        return !hasModelRule;
    }

    private boolean matchesRegex(String expression, String modelName) {
        if (expression.isEmpty()) {
            return false;
        }
        try {
            return Pattern.compile(expression).matcher(modelName).find();
        } catch (PatternSyntaxException exception) {
            return false;
        }
    }

    private String resolveAdvancedEndpointType(String incomingPath) {
        // 只识别 Go AdvancedCustom 已注册的入站协议路径。
        return switch (incomingPath) {
            case "/v1/chat/completions" -> ENDPOINT_OPENAI;
            case "/v1/responses" -> ENDPOINT_OPENAI_RESPONSE;
            case "/v1/responses/compact" -> ENDPOINT_OPENAI_RESPONSE_COMPACT;
            case "/v1/messages" -> ENDPOINT_ANTHROPIC;
            case "/v1/rerank" -> ENDPOINT_JINA_RERANK;
            case "/v1/images/generations" -> ENDPOINT_IMAGE_GENERATION;
            case "/v1/embeddings" -> ENDPOINT_EMBEDDINGS;
            default -> isGeminiIncomingPath(incomingPath) ? ENDPOINT_GEMINI : null;
        };
    }

    private boolean isGeminiIncomingPath(String incomingPath) {
        return incomingPath.startsWith("/v1beta/models/")
                && (incomingPath.contains(":generateContent") || incomingPath.contains(":streamGenerateContent"));
    }

    private boolean isOpenAiResponseOnlyModel(String modelName) {
        if (modelName == null) {
            return false;
        }
        for (String responseOnlyModel : OPENAI_RESPONSE_ONLY_MODELS) {
            if (modelName.contains(responseOnlyModel)) {
                return true;
            }
        }
        return false;
    }

    private boolean isImageGenerationModel(String modelName) {
        if (modelName == null) {
            return false;
        }
        String normalizedModelName = modelName.toLowerCase();
        for (String rule : IMAGE_GENERATION_MODELS) {
            // imagen 使用前缀规则，其余规则按 Go 的包含语义匹配。
            if (normalizedModelName.contains(rule)) {
                return true;
            }
            if (rule.startsWith("prefix:") && normalizedModelName.startsWith(rule.substring("prefix:".length()))) {
                return true;
            }
        }
        return false;
    }
}
