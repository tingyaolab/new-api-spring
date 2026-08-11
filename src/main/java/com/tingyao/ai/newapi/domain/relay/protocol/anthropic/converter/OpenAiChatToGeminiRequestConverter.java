package com.tingyao.ai.newapi.domain.relay.protocol.anthropic.converter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.config.GeminiGenerationConfigMapper;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.media.GeminiMediaResolver;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.schema.GeminiSchemaCleaner;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.signature.GeminiThoughtSignatureService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 将 OpenAI Chat 请求转换为 Gemini GenerateContent 请求。 */
@Component
public class OpenAiChatToGeminiRequestConverter {

    /** Gemini 四类基础安全策略。 */
    private static final List<String> SAFETY_CATEGORIES = List.of(
            "HARM_CATEGORY_HARASSMENT", "HARM_CATEGORY_HATE_SPEECH",
            "HARM_CATEGORY_SEXUALLY_EXPLICIT", "HARM_CATEGORY_DANGEROUS_CONTENT"
    );

    private final ObjectMapper objectMapper;
    private final GeminiSettingsResolver settingsResolver;
    private final GeminiGenerationConfigMapper generationConfigMapper;
    private final GeminiSchemaCleaner schemaCleaner;
    private final GeminiMediaResolver mediaResolver;
    private final GeminiThoughtSignatureService thoughtSignatureService;

    public OpenAiChatToGeminiRequestConverter(ObjectMapper objectMapper,
                                               GeminiSettingsResolver settingsResolver,
                                               GeminiGenerationConfigMapper generationConfigMapper,
                                               GeminiSchemaCleaner schemaCleaner,
                                               GeminiMediaResolver mediaResolver,
                                               GeminiThoughtSignatureService thoughtSignatureService) {
        this.objectMapper = objectMapper;
        this.settingsResolver = settingsResolver;
        this.generationConfigMapper = generationConfigMapper;
        this.schemaCleaner = schemaCleaner;
        this.mediaResolver = mediaResolver;
        this.thoughtSignatureService = thoughtSignatureService;
    }

    public ObjectNode convert(RelayContext relayContext, ObjectNode openAiRequest) {
        if (openAiRequest == null) {
            throw invalidInput();
        }
        // 生成参数、工具与消息分别交给单一职责组件处理。
        ObjectNode geminiRequest = objectMapper.createObjectNode();
        generationConfigMapper.append(relayContext, openAiRequest, geminiRequest);
        appendSafetySettings(geminiRequest);
        boolean hasFunctions = appendTools(openAiRequest.path("tools"), geminiRequest);
        appendToolConfig(openAiRequest.get("tool_choice"), hasFunctions, geminiRequest);
        appendContents(openAiRequest.path("messages"), geminiRequest);
        return geminiRequest;
    }

    private void appendSafetySettings(ObjectNode geminiRequest) {
        ArrayNode safetySettings = geminiRequest.putArray("safetySettings");
        for (String category : SAFETY_CATEGORIES) {
            ObjectNode safetySetting = safetySettings.addObject();
            safetySetting.put("category", category);
            safetySetting.put("threshold", settingsResolver.resolveSafetyThreshold(category));
        }
    }

    private boolean appendTools(JsonNode toolsNode, ObjectNode geminiRequest) {
        if (!toolsNode.isArray() || toolsNode.isEmpty()) {
            return false;
        }
        ArrayNode geminiTools = geminiRequest.putArray("tools");
        ArrayNode functionDeclarations = objectMapper.createArrayNode();
        for (JsonNode toolNode : toolsNode) {
            appendTool(toolNode, geminiTools, functionDeclarations);
        }
        if (!functionDeclarations.isEmpty()) {
            geminiTools.addObject().set("functionDeclarations", functionDeclarations);
        }
        return !functionDeclarations.isEmpty();
    }

    private void appendTool(JsonNode toolNode, ArrayNode geminiTools, ArrayNode functions) {
        JsonNode function = toolNode.path("function");
        String functionName = function.path("name").asText();
        if (functionName.isBlank() || appendNativeTool(functionName, geminiTools)) {
            return;
        }
        ObjectNode declaration = functions.addObject();
        declaration.put("name", functionName);
        copyTextField(function, declaration, "description");
        JsonNode parameters = function.get("parameters");
        if (shouldKeepParameters(parameters)) {
            declaration.set("parameters", schemaCleaner.clean(parameters));
        }
    }

    private boolean appendNativeTool(String name, ArrayNode tools) {
        if ("googleSearch".equals(name) || "codeExecution".equals(name) || "urlContext".equals(name)) {
            tools.addObject().putObject(name);
            return true;
        }
        return false;
    }

    private boolean shouldKeepParameters(JsonNode parameters) {
        if (parameters == null || !parameters.isObject()) {
            return false;
        }
        JsonNode properties = parameters.get("properties");
        return properties == null || !properties.isObject() || !properties.isEmpty();
    }

    private void appendToolConfig(JsonNode toolChoice, boolean hasFunctions, ObjectNode target) {
        if (!hasFunctions || toolChoice == null || toolChoice.isNull()) {
            return;
        }
        // Gemini 仅在存在函数声明时接受函数调用约束。
        ObjectNode functionCallingConfig = target.putObject("toolConfig").putObject("functionCallingConfig");
        if (toolChoice.isTextual()) {
            functionCallingConfig.put("mode", mapToolChoiceMode(toolChoice.asText()));
            return;
        }
        String functionName = toolChoice.path("function").path("name").asText();
        if (!functionName.isBlank()) {
            functionCallingConfig.put("mode", "ANY");
            functionCallingConfig.putArray("allowedFunctionNames").add(functionName);
        } else {
            functionCallingConfig.put("mode", "AUTO");
        }
    }

    private String mapToolChoiceMode(String toolChoice) {
        return switch (toolChoice.toLowerCase(Locale.ROOT)) {
            case "none" -> "NONE";
            case "required" -> "ANY";
            default -> "AUTO";
        };
    }

    private void appendContents(JsonNode messagesNode, ObjectNode geminiRequest) {
        ArrayNode contents = geminiRequest.putArray("contents");
        if (!messagesNode.isArray()) {
            return;
        }
        List<String> systemContents = new ArrayList<>();
        Map<String, String> toolCallNames = new HashMap<>();
        for (JsonNode message : messagesNode) {
            appendMessage(message, contents, systemContents, toolCallNames);
        }
        if (!systemContents.isEmpty()) {
            geminiRequest.putObject("systemInstruction").putArray("parts")
                    .addObject().put("text", String.join("\n", systemContents));
        }
    }

    private void appendMessage(JsonNode message, ArrayNode contents, List<String> systemContents,
                               Map<String, String> toolCallNames) {
        String role = message.path("role").asText();
        if ("system".equals(role) || "developer".equals(role)) {
            systemContents.add(readMessageContent(message.get("content")));
            return;
        }
        if ("tool".equals(role) || "function".equals(role)) {
            appendToolResponse(message, contents, toolCallNames);
            return;
        }
        boolean assistant = "assistant".equals(role);
        ObjectNode content = objectMapper.createObjectNode();
        content.put("role", assistant ? "model" : role);
        ArrayNode parts = content.putArray("parts");
        // Go 优先将签名放在首个函数调用，否则回退到首个文本片段。
        boolean signatureAttached = appendFunctionCalls(message.path("tool_calls"), parts, toolCallNames, assistant);
        appendMessageParts(message.get("content"), parts);
        if (assistant && !signatureAttached) {
            attachSignatureToFirstText(parts);
        }
        if (!parts.isEmpty()) {
            contents.add(content);
        }
    }

    private boolean appendFunctionCalls(JsonNode toolCalls, ArrayNode parts,
                                        Map<String, String> toolCallNames, boolean assistant) {
        if (!toolCalls.isArray()) {
            return false;
        }
        boolean signatureAttached = false;
        for (JsonNode toolCall : toolCalls) {
            JsonNode function = toolCall.path("function");
            String functionName = function.path("name").asText();
            if (functionName.isBlank()) {
                continue;
            }
            ObjectNode part = parts.addObject();
            ObjectNode functionCall = part.putObject("functionCall");
            functionCall.put("name", functionName);
            functionCall.set("args", parseFunctionArguments(function.path("arguments").asText()));
            if (assistant && !signatureAttached) {
                thoughtSignatureService.attach(part);
                signatureAttached = thoughtSignatureService.isEnabled();
            }
            String toolCallId = toolCall.path("id").asText();
            if (!toolCallId.isBlank()) {
                toolCallNames.put(toolCallId, functionName);
            }
        }
        return signatureAttached;
    }

    private void appendMessageParts(JsonNode content, ArrayNode parts) {
        if (content == null || content.isNull()) {
            return;
        }
        if (content.isTextual()) {
            appendTextOrMarkdownImages(content.asText(), parts);
            return;
        }
        if (!content.isArray()) {
            return;
        }
        for (JsonNode contentPart : content) {
            appendContentPart(contentPart, parts);
        }
    }

    private void appendContentPart(JsonNode contentPart, ArrayNode parts) {
        String type = contentPart.path("type").asText();
        if ("text".equals(type)) {
            appendTextOrMarkdownImages(contentPart.path("text").asText(), parts);
            return;
        }
        if ("image_url".equals(type) || "video_url".equals(type)) {
            JsonNode reference = contentPart.path(type);
            mediaResolver.append(reference.isTextual() ? reference.asText() : reference.path("url").asText(), "", parts);
            return;
        }
        if ("input_audio".equals(type)) {
            JsonNode audio = contentPart.path("input_audio");
            mediaResolver.append(audio.path("data").asText(), "audio/" + audio.path("format").asText(), parts);
            return;
        }
        if ("file".equals(type)) {
            JsonNode file = contentPart.path("file");
            String data = file.path("file_data").asText();
            mediaResolver.append(data, inferMimeType(file.path("filename").asText()), parts);
        }
    }

    private void appendTextOrMarkdownImages(String text, ArrayNode parts) {
        if (text == null || text.isEmpty()) {
            return;
        }
        // 兼容 SDK 将 data URL 图片嵌入 Markdown 的历史请求格式。
        String remaining = text;
        boolean foundImage = false;
        while (true) {
            int imageStart = remaining.indexOf("![");
            int dataStart = imageStart < 0 ? -1 : remaining.indexOf("](data:", imageStart);
            if (imageStart < 0 || dataStart < 0) {
                break;
            }
            int dataEnd = remaining.indexOf(')', dataStart + 2);
            if (dataEnd < 0) {
                break;
            }
            foundImage = true;
            if (imageStart > 0) {
                parts.addObject().put("text", remaining.substring(0, imageStart));
            }
            mediaResolver.append(remaining.substring(dataStart + 2, dataEnd), "", parts);
            remaining = remaining.substring(dataEnd + 1);
        }
        if (!foundImage || !remaining.isEmpty()) {
            parts.addObject().put("text", foundImage ? remaining : text);
        }
    }

    private void attachSignatureToFirstText(ArrayNode parts) {
        if (!thoughtSignatureService.isEnabled()) {
            return;
        }
        for (JsonNode part : parts) {
            if (part.has("text") && part instanceof ObjectNode objectPart) {
                thoughtSignatureService.attach(objectPart);
                return;
            }
        }
    }

    private void appendToolResponse(JsonNode message, ArrayNode contents, Map<String, String> toolCallNames) {
        ObjectNode userContent = resolveToolResponseContent(contents);
        ArrayNode parts = (ArrayNode) userContent.get("parts");
        String callId = message.path("tool_call_id").asText();
        String name = message.path("name").asText();
        if (name.isBlank()) {
            name = toolCallNames.getOrDefault(callId, "");
        }
        ObjectNode response = parts.addObject().putObject("functionResponse");
        response.put("name", name);
        response.set("response", parseToolResponse(message.get("content")));
    }

    private ObjectNode resolveToolResponseContent(ArrayNode contents) {
        if (contents.isEmpty() || "model".equals(contents.get(contents.size() - 1).path("role").asText())) {
            ObjectNode userContent = contents.addObject();
            userContent.put("role", "user");
            userContent.putArray("parts");
            return userContent;
        }
        return (ObjectNode) contents.get(contents.size() - 1);
    }

    private JsonNode parseFunctionArguments(String arguments) {
        if (arguments == null || arguments.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode parsed = objectMapper.readTree(arguments);
            if (parsed != null && parsed.isObject()) {
                return parsed;
            }
        } catch (Exception exception) {
            // 参数异常统一转换为对外 i18n 业务错误。
        }
        throw invalidInput();
    }

    private JsonNode parseToolResponse(JsonNode content) {
        String rawContent = content == null ? "" : content.asText();
        try {
            JsonNode parsed = objectMapper.readTree(rawContent);
            if (parsed != null && parsed.isObject()) {
                return parsed;
            }
            if (parsed != null && parsed.isArray()) {
                return objectMapper.createObjectNode().set("result", parsed);
            }
        } catch (Exception exception) {
            // 非 JSON 工具结果按 Go 语义包装为 content 字段。
        }
        return objectMapper.createObjectNode().put("content", rawContent);
    }

    private String readMessageContent(JsonNode content) {
        if (content == null || content.isNull()) {
            return "";
        }
        if (content.isTextual()) {
            return content.asText();
        }
        StringBuilder text = new StringBuilder();
        if (content.isArray()) {
            for (JsonNode part : content) {
                if ("text".equals(part.path("type").asText())) {
                    text.append(part.path("text").asText());
                }
            }
        }
        return text.toString();
    }

    private String inferMimeType(String filename) {
        String lowerName = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (lowerName.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (lowerName.endsWith(".txt")) {
            return "text/plain";
        }
        if (lowerName.endsWith(".png")) {
            return "image/png";
        }
        if (lowerName.endsWith(".jpg") || lowerName.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (lowerName.endsWith(".webp")) {
            return "image/webp";
        }
        if (lowerName.endsWith(".wav")) {
            return "audio/wav";
        }
        if (lowerName.endsWith(".mp3")) {
            return "audio/mpeg";
        }
        if (lowerName.endsWith(".mp4")) {
            return "video/mp4";
        }
        return "";
    }

    private void copyTextField(JsonNode source, ObjectNode target, String fieldName) {
        JsonNode value = source.get(fieldName);
        if (value != null && value.isTextual() && !value.asText().isBlank()) {
            target.put(fieldName, value.asText());
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }
}
