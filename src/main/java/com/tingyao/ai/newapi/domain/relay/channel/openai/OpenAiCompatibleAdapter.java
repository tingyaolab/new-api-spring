package com.tingyao.ai.newapi.domain.relay.channel.openai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayContext;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.image.model.ImageRelayContext;
import com.tingyao.ai.newapi.domain.relay.channel.ali.AliDashScopeCompatibleSupport;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiRequestMode;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiSettingsResolver;
import com.tingyao.ai.newapi.domain.relay.channel.vertex.VertexOpenSourceAdapter;
import com.tingyao.ai.newapi.domain.relay.common.RelayContext;
import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayNonStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamClient;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamUpstreamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.domain.relay.override.HeaderOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.ParamOverrideEngine;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideResult;
import com.tingyao.ai.newapi.domain.relay.filter.ChannelRequestFieldFilter;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.InputStream;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
@Service
public class OpenAiCompatibleAdapter implements RelayNonStreamUpstreamClient, RelayStreamUpstreamClient {

    private static final Set<String> RESPONSE_HEADER_ALLOWLIST = Set.of(
            HttpHeaders.CONTENT_TYPE.toLowerCase(Locale.ROOT),
            HttpHeaders.CACHE_CONTROL.toLowerCase(Locale.ROOT),
            HttpHeaders.RETRY_AFTER.toLowerCase(Locale.ROOT),
            "x-request-id",
            "request-id",
            "openai-processing-ms",
            "openai-version"
    );
    private static final String LOCAL_REQUEST_ID_HEADER = "x-oneapi-request-id";

    private final WebClient.Builder webClientBuilder;
    private final HttpClient upstreamHttpClient;
    private final ObjectMapper objectMapper;
    private final ChannelKeyCodec channelKeyCodec;
    private final AliDashScopeCompatibleSupport aliDashScopeCompatibleSupport;
    private final VertexAiSettingsResolver vertexAiSettingsResolver;
    private final VertexOpenSourceAdapter vertexOpenSourceAdapter;
    private final ParamOverrideEngine paramOverrideEngine;
    private final HeaderOverrideEngine headerOverrideEngine;
    private final ChannelRequestFieldFilter channelRequestFieldFilter;

    @Autowired
    public OpenAiCompatibleAdapter(WebClient.Builder webClientBuilder,
                                   HttpClient upstreamHttpClient,
                                   ObjectMapper objectMapper,
                                   ChannelKeyCodec channelKeyCodec,
                                   AliDashScopeCompatibleSupport aliDashScopeCompatibleSupport,
                                   VertexAiSettingsResolver vertexAiSettingsResolver,
                                   VertexOpenSourceAdapter vertexOpenSourceAdapter,
                                   ParamOverrideEngine paramOverrideEngine,
                                   HeaderOverrideEngine headerOverrideEngine,
                                   ChannelRequestFieldFilter channelRequestFieldFilter) {
        this.webClientBuilder = webClientBuilder;
        this.upstreamHttpClient = upstreamHttpClient;
        this.objectMapper = objectMapper;
        this.channelKeyCodec = channelKeyCodec;
        this.aliDashScopeCompatibleSupport = aliDashScopeCompatibleSupport;
        this.vertexAiSettingsResolver = vertexAiSettingsResolver;
        this.vertexOpenSourceAdapter = vertexOpenSourceAdapter;
        this.paramOverrideEngine = paramOverrideEngine;
        this.headerOverrideEngine = headerOverrideEngine;
        this.channelRequestFieldFilter = channelRequestFieldFilter;
    }

    /** 保留既有测试和独立调用的构造方式。 */
    public OpenAiCompatibleAdapter(WebClient.Builder webClientBuilder,
                                   HttpClient upstreamHttpClient,
                                   ObjectMapper objectMapper,
                                   ChannelKeyCodec channelKeyCodec,
                                   AliDashScopeCompatibleSupport aliDashScopeCompatibleSupport,
                                   VertexAiSettingsResolver vertexAiSettingsResolver,
                                   VertexOpenSourceAdapter vertexOpenSourceAdapter,
                                   ParamOverrideEngine paramOverrideEngine,
                                   HeaderOverrideEngine headerOverrideEngine) {
        this(webClientBuilder, upstreamHttpClient, objectMapper, channelKeyCodec,
                aliDashScopeCompatibleSupport, vertexAiSettingsResolver, vertexOpenSourceAdapter,
                paramOverrideEngine, headerOverrideEngine, new ChannelRequestFieldFilter(objectMapper));
    }

    public RelayHttpResponse invoke(RelayContext relayContext) {
        return invoke(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 供协议转换入口复用既有 OpenAI 上游调用、覆盖与鉴权链路。 */
    public RelayHttpResponse invoke(RelayContext relayContext, JsonNode requestBody) {
        if (isVertexOpenSourceChannel(relayContext)) {
            return vertexOpenSourceAdapter.invoke(relayContext, requestBody);
        }
        String channelKey = resolveChannelKey(relayContext);
        PreparedRelayRequest preparedRequest = prepareRelayRequest(relayContext, channelKey, requestBody);

        return webClientBuilder.build()
                .post()
                .uri(aliDashScopeCompatibleSupport.buildUpstreamUrl(relayContext))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                .headers(headers -> {
                    applyChannelHeaders(headers, relayContext);
                    headerOverrideEngine.apply(headers, preparedRequest.getHeaders());
                })
                .bodyValue(preparedRequest.getBody())
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream returned an invalid response"))
                .onErrorMap(exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Relay upstream response is empty"));
    }

    public RelayStreamUpstreamResponse openStream(RelayContext relayContext) {
        return openStream(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 供流式协议转换入口提交转换后的 OpenAI Chat 请求体。 */
    public RelayStreamUpstreamResponse openStream(RelayContext relayContext, JsonNode requestBody) {
        if (isVertexOpenSourceChannel(relayContext)) {
            return vertexOpenSourceAdapter.openStream(relayContext, requestBody);
        }
        String channelKey = resolveChannelKey(relayContext);
        PreparedRelayRequest preparedRequest = prepareRelayRequest(relayContext, channelKey, requestBody);

        try {
            HttpRequest.Builder requestBuilder = HttpRequest.newBuilder()
                    .uri(URI.create(aliDashScopeCompatibleSupport.buildUpstreamUrl(relayContext)))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header(HttpHeaders.ACCEPT, MediaType.TEXT_EVENT_STREAM_VALUE)
                    .POST(HttpRequest.BodyPublishers.ofString(preparedRequest.getBody()));
            applyChannelHeaders(requestBuilder, relayContext);
            headerOverrideEngine.apply(requestBuilder, preparedRequest.getHeaders());

            HttpResponse<InputStream> upstreamResponse = upstreamHttpClient.send(
                    requestBuilder.build(),
                    HttpResponse.BodyHandlers.ofInputStream()
            );
            HttpStatusCode statusCode = HttpStatusCode.valueOf(upstreamResponse.statusCode());
            HttpHeaders upstreamHeaders = toSpringHeaders(upstreamResponse);
            HttpHeaders responseHeaders = filterRelayResponseHeaders(upstreamHeaders);
            String upstreamRequestId = resolveUpstreamRequestId(upstreamHeaders);
            if (!isSuccess(statusCode.value())) {
                // Non-2xx stream responses are usually JSON error payloads and should be buffered once for passthrough.
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            responseHeaders,
                            readResponseBody(bodyStream),
                            "upstream returned non-2xx response before stream started",
                            upstreamRequestId
                    );
                }
            }
            if (!isEventStreamResponse(responseHeaders)) {
                // Some upstreams ignore `stream=true` and still return a normal JSON body with 200.
                try (InputStream bodyStream = upstreamResponse.body()) {
                    return RelayStreamUpstreamResponse.buffered(
                            statusCode,
                            responseHeaders,
                            readResponseBody(bodyStream),
                            buildUnexpectedContentTypeReason(responseHeaders),
                            upstreamRequestId
                    );
                }
            }
            return RelayStreamUpstreamResponse.stream(statusCode, responseHeaders, upstreamResponse.body(), upstreamRequestId);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.BAD_GATEWAY, "Relay upstream stream request failed");
        }
    }

    public RelayHttpResponse invokeAudioMultipart(AudioRelayContext audioRelayContext,
                                                  MultipartHttpServletRequest request) {
        String channelKey = resolveChannelKey(audioRelayContext);
        MultipartBodyBuilder multipartBodyBuilder = buildAudioMultipartBody(audioRelayContext, request);

        return webClientBuilder.build()
                .post()
                .uri(audioRelayContext.getSelectedChannel().getBaseUrl() + resolveAudioPath(audioRelayContext.getValidatedRequest().getRelayMode()))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                .headers(headers -> {
                    applyChannelHeaders(headers, audioRelayContext.getSelectedChannel());
                    headerOverrideEngine.apply(headers, resolveAudioHeaders(audioRelayContext, channelKey, request));
                })
                .bodyValue(multipartBodyBuilder.build())
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Audio upstream returned an invalid response"))
                .onErrorMap(exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Audio upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Audio upstream response is empty"));
    }

    /** OpenAI-compatible 图片编辑 JSON 请求使用模型映射后的标准编辑路径。 */
    public RelayHttpResponse invokeImageEditJson(ImageRelayContext imageRelayContext) {
        String channelKey = resolveChannelKey(imageRelayContext);
        PreparedRelayRequest preparedRequest = prepareImageEditJsonRequest(imageRelayContext, channelKey);
        return webClientBuilder.build()
                .post()
                .uri(resolveImageEditUrl(imageRelayContext))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                .headers(headers -> {
                    applyChannelHeaders(headers, imageRelayContext.getSelectedChannel());
                    headerOverrideEngine.apply(headers, preparedRequest.getHeaders());
                })
                .bodyValue(preparedRequest.getBody())
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> imageEditUpstreamFailure(ErrorCode.BAD_GATEWAY))
                .onErrorMap(exception -> imageEditUpstreamFailure(ErrorCode.BAD_GATEWAY))
                .blockOptional()
                .orElseThrow(() -> imageEditUpstreamFailure(ErrorCode.SYSTEM_ERROR));
    }

    /** Go 会重建 multipart 图片编辑请求，但不会在该字节流路径应用参数覆盖。 */
    public RelayHttpResponse invokeImageEditMultipart(ImageRelayContext imageRelayContext,
                                                       MultipartHttpServletRequest request) {
        String channelKey = resolveChannelKey(imageRelayContext);
        MultipartBodyBuilder multipartBodyBuilder = buildImageEditMultipartBody(imageRelayContext, request);
        return webClientBuilder.build()
                .post()
                .uri(resolveImageEditUrl(imageRelayContext))
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .accept(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                .headers(headers -> {
                    applyChannelHeaders(headers, imageRelayContext.getSelectedChannel());
                    headerOverrideEngine.apply(headers, resolveImageEditHeaders(imageRelayContext, channelKey));
                })
                .bodyValue(multipartBodyBuilder.build())
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(String.class)
                        .defaultIfEmpty("")
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> imageEditUpstreamFailure(ErrorCode.BAD_GATEWAY))
                .onErrorMap(exception -> imageEditUpstreamFailure(ErrorCode.BAD_GATEWAY))
                .blockOptional()
                .orElseThrow(() -> imageEditUpstreamFailure(ErrorCode.SYSTEM_ERROR));
    }

    private String resolveChannelKey(RelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private String resolveChannelKey(ImageRelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    private String resolveUpstreamModel(RelayContext relayContext) {
        String model = relayContext.getUpstreamModel();
        if ("/v1/responses/compact".equals(relayContext.getValidatedRequest().getRequestPath())
                && model != null && model.endsWith("-openai-compact")) {
            return model.substring(0, model.length() - "-openai-compact".length());
        }
        return model;
    }

    private boolean isVertexOpenSourceChannel(RelayContext relayContext) {
        return relayContext != null
                && relayContext.getSelectedChannel() != null
                && vertexAiSettingsResolver.isVertexChannel(relayContext.getSelectedChannel())
                && vertexAiSettingsResolver.resolveRequestMode(relayContext.getUpstreamModel())
                == VertexAiRequestMode.OPEN_SOURCE;
    }

    private String resolveChannelKey(AudioRelayContext relayContext) {
        if (relayContext.getUsingKey() != null && !relayContext.getUsingKey().isBlank()) {
            return relayContext.getUsingKey();
        }
        return channelKeyCodec.decode(relayContext.getSelectedChannel());
    }

    public RelayHttpResponse invokeAudioSpeech(AudioRelayContext audioRelayContext) {
        String channelKey = resolveChannelKey(audioRelayContext);
        String upstreamBody = buildAudioSpeechBody(audioRelayContext);
        return webClientBuilder.build()
                .post()
                .uri(audioRelayContext.getSelectedChannel().getBaseUrl() + "/v1/audio/speech")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.ALL)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + channelKey)
                .headers(headers -> {
                    applyChannelHeaders(headers, audioRelayContext.getSelectedChannel());
                    headerOverrideEngine.apply(headers, resolveAudioHeaders(audioRelayContext, channelKey, null));
                })
                .bodyValue(upstreamBody)
                .exchangeToMono(clientResponse -> clientResponse.bodyToMono(byte[].class)
                        .defaultIfEmpty(new byte[0])
                        .map(body -> new RelayHttpResponse(
                                clientResponse.statusCode(),
                                filterRelayResponseHeaders(clientResponse.headers().asHttpHeaders()),
                                new String(body, StandardCharsets.UTF_8),
                                body,
                                resolveUpstreamRequestId(clientResponse.headers().asHttpHeaders())
                        )))
                .onErrorMap(WebClientResponseException.class,
                        exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Audio speech upstream returned an invalid response"))
                .onErrorMap(exception -> new BusinessException(ErrorCode.BAD_GATEWAY, "Audio speech upstream request failed"))
                .blockOptional()
                .orElseThrow(() -> new BusinessException(ErrorCode.SYSTEM_ERROR, "Audio speech upstream response is empty"));
    }

    private String buildAudioSpeechBody(AudioRelayContext audioRelayContext) {
        String jsonBody = audioRelayContext.getValidatedRequest().getJsonBody();
        if (jsonBody == null || jsonBody.isBlank()) {
            ObjectNode objectNode = objectMapper.createObjectNode();
            objectNode.put("model", audioRelayContext.getUpstreamModel());
            try {
                return serializeAudioSpeechOverride(audioRelayContext, objectNode);
            } catch (Exception exception) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Audio speech request body is invalid");
            }
        }
        try {
            JsonNode rootNode = objectMapper.readTree(jsonBody);
            ObjectNode objectNode = rootNode != null && rootNode.isObject()
                    ? ((ObjectNode) rootNode).deepCopy()
                    : objectMapper.createObjectNode();
            objectNode.put("model", audioRelayContext.getUpstreamModel());
            return serializeAudioSpeechOverride(audioRelayContext, objectNode);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Audio speech request body is invalid");
        }
    }

    private MultipartBodyBuilder buildAudioMultipartBody(AudioRelayContext audioRelayContext,
                                                         MultipartHttpServletRequest request) {
        MultipartBodyBuilder multipartBodyBuilder = new MultipartBodyBuilder();
        for (Map.Entry<String, String[]> parameterEntry : request.getParameterMap().entrySet()) {
            String parameterName = parameterEntry.getKey();
            if ("model".equals(parameterName)) {
                continue;
            }
            for (String value : parameterEntry.getValue()) {
                multipartBodyBuilder.part(parameterName, value == null ? "" : value);
            }
        }
        multipartBodyBuilder.part("model", audioRelayContext.getUpstreamModel());
        request.getMultiFileMap().forEach((partName, files) -> files.forEach(file -> addMultipartFile(multipartBodyBuilder, partName, file)));
        return multipartBodyBuilder;
    }

    private void addMultipartFile(MultipartBodyBuilder multipartBodyBuilder, String partName, MultipartFile file) {
        try {
            ByteArrayResource resource = new NamedByteArrayResource(file.getBytes(), file.getOriginalFilename());
            var partBuilder = multipartBodyBuilder.part(partName, resource)
                    .filename(file.getOriginalFilename() == null ? "file" : file.getOriginalFilename());
            if (file.getContentType() != null && !file.getContentType().isBlank()) {
                partBuilder.contentType(MediaType.parseMediaType(file.getContentType()));
            }
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Failed to read multipart audio file");
        }
    }

    private String resolveAudioPath(AudioRelayMode relayMode) {
        return switch (relayMode) {
            case TRANSCRIPTION -> "/v1/audio/transcriptions";
            case TRANSLATION -> "/v1/audio/translations";
            case SPEECH -> "/v1/audio/speech";
        };
    }

    private Map<String, String> resolveAudioHeaders(AudioRelayContext audioRelayContext,
                                                    String channelKey,
                                                    MultipartHttpServletRequest request) {
        Map<String, String> clientHeaders = new java.util.LinkedHashMap<>();
        if (request != null) {
            request.getHeaderNames().asIterator().forEachRemaining(name -> clientHeaders.put(name, request.getHeader(name)));
        }
        return headerOverrideEngine.resolve(
                audioRelayContext.getSelectedChannel().getHeaderOverride(),
                Map.of(),
                clientHeaders,
                channelKey,
                false
        );
    }

    private RelayOverrideResult buildUpstreamBody(RelayContext relayContext) {
        return buildUpstreamBody(relayContext, relayContext.getValidatedRequest().getRootNode());
    }

    /** 模型映射完成后应用渠道参数覆盖，对齐 Go compatible handler。 */
    private String serializeAudioSpeechOverride(AudioRelayContext audioRelayContext, ObjectNode requestBody)
            throws com.fasterxml.jackson.core.JsonProcessingException {
        RelayOverrideResult overrideResult = paramOverrideEngine.apply(audioRelayContext, requestBody);
        return objectMapper.writeValueAsString(overrideResult.getRequestBody());
    }

    private PreparedRelayRequest prepareImageEditJsonRequest(ImageRelayContext imageRelayContext, String channelKey) {
        try {
            JsonNode sourceNode = imageRelayContext.getValidatedRequest().getRootNode().deepCopy();
            if (!(sourceNode instanceof ObjectNode objectNode)) {
                throw invalidImageEditRequest();
            }
            objectNode.put("model", imageRelayContext.getUpstreamModel());
            RelayOverrideResult overrideResult = paramOverrideEngine.apply(imageRelayContext, objectNode);
            Map<String, String> headers = headerOverrideEngine.resolve(
                    imageRelayContext.getSelectedChannel().getHeaderOverride(),
                    overrideResult.getRuntimeHeaders(),
                    imageRelayContext.getRequestHeaders(),
                    channelKey,
                    false,
                    overrideResult.isRuntimeHeadersFinal()
            );
            JsonNode filteredBody = channelRequestFieldFilter.filter(
                    imageRelayContext.getSelectedChannel(), overrideResult.getRequestBody());
            return new PreparedRelayRequest(objectMapper.writeValueAsString(filteredBody), headers);
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw imageEditUpstreamFailure(ErrorCode.SYSTEM_ERROR);
        }
    }

    private MultipartBodyBuilder buildImageEditMultipartBody(ImageRelayContext imageRelayContext,
                                                              MultipartHttpServletRequest request) {
        MultipartBodyBuilder multipartBodyBuilder = new MultipartBodyBuilder();
        request.getParameterMap().forEach((parameterName, values) -> {
            if ("model".equals(parameterName) || values == null) {
                return;
            }
            for (String value : values) {
                multipartBodyBuilder.part(parameterName, value == null ? "" : value);
            }
        });
        multipartBodyBuilder.part("model", imageRelayContext.getUpstreamModel());
        List<MultipartFile> imageFiles = resolveImageEditFiles(request);
        String imageFieldName = imageFiles.size() > 1 ? "image[]" : "image";
        for (MultipartFile imageFile : imageFiles) {
            addImageEditMultipartFile(multipartBodyBuilder, imageFieldName, imageFile);
        }
        List<MultipartFile> maskFiles = request.getFiles("mask");
        if (!maskFiles.isEmpty()) {
            addImageEditMultipartFile(multipartBodyBuilder, "mask", maskFiles.get(0));
        }
        return multipartBodyBuilder;
    }

    private List<MultipartFile> resolveImageEditFiles(MultipartHttpServletRequest request) {
        List<MultipartFile> imageFiles = request.getFiles("image");
        if (!imageFiles.isEmpty()) {
            return imageFiles;
        }
        imageFiles = request.getFiles("image[]");
        if (!imageFiles.isEmpty()) {
            return imageFiles;
        }
        List<MultipartFile> indexedImageFiles = new ArrayList<>();
        request.getMultiFileMap().forEach((fieldName, files) -> {
            if (fieldName.startsWith("image[")) {
                indexedImageFiles.addAll(files);
            }
        });
        return indexedImageFiles;
    }

    private void addImageEditMultipartFile(MultipartBodyBuilder multipartBodyBuilder,
                                           String partName,
                                           MultipartFile file) {
        try {
            ByteArrayResource resource = new NamedByteArrayResource(file.getBytes(), file.getOriginalFilename());
            var partBuilder = multipartBodyBuilder.part(partName, resource)
                    .filename(file.getOriginalFilename() == null ? "image" : file.getOriginalFilename());
            partBuilder.contentType(resolveImageEditContentType(file.getOriginalFilename()));
        } catch (Exception exception) {
            throw invalidImageEditRequest();
        }
    }

    private MediaType resolveImageEditContentType(String filename) {
        String normalizedFilename = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (normalizedFilename.endsWith(".jpg") || normalizedFilename.endsWith(".jpeg")
                || normalizedFilename.endsWith(".jp")) {
            return MediaType.IMAGE_JPEG;
        }
        if (normalizedFilename.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        }
        return MediaType.IMAGE_PNG;
    }

    private Map<String, String> resolveImageEditHeaders(ImageRelayContext imageRelayContext, String channelKey) {
        return headerOverrideEngine.resolve(
                imageRelayContext.getSelectedChannel().getHeaderOverride(),
                Map.of(),
                imageRelayContext.getRequestHeaders(),
                channelKey,
                false
        );
    }

    private String resolveImageEditUrl(ImageRelayContext imageRelayContext) {
        String baseUrl = imageRelayContext.getSelectedChannel().getBaseUrl();
        if (baseUrl == null || baseUrl.isBlank()) {
            return "/v1/images/edits";
        }
        String normalizedBaseUrl = baseUrl.trim();
        while (normalizedBaseUrl.endsWith("/")) {
            normalizedBaseUrl = normalizedBaseUrl.substring(0, normalizedBaseUrl.length() - 1);
        }
        return normalizedBaseUrl + "/v1/images/edits";
    }

    private I18nBusinessException invalidImageEditRequest() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    private I18nBusinessException imageEditUpstreamFailure(ErrorCode errorCode) {
        return new I18nBusinessException(errorCode, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }

    private RelayOverrideResult buildUpstreamBody(RelayContext relayContext, JsonNode requestBody) {
        try {
            JsonNode rootNode = requestBody.deepCopy();
            if (rootNode instanceof ObjectNode objectNode) {
                if ("/pg/chat/completions".equals(relayContext.getValidatedRequest().getRequestPath())) {
                    // group 仅用于 Playground 的本地选路，不能作为 OpenAI 参数发送给渠道。
                    objectNode.remove("group");
                }
                // Model mapping should be applied once here so the original request body stays untouched for logging/billing later.
                objectNode.put("model", resolveUpstreamModel(relayContext));
                if (Boolean.TRUE.equals(relayContext.getValidatedRequest().getRequest().getStream())) {
                    // Force include_usage on stream requests so usage extraction does not rely on caller-side awareness.
                    ObjectNode streamOptionsNode = objectNode.with("stream_options");
                    streamOptionsNode.put("include_usage", true);
                }
                aliDashScopeCompatibleSupport.customizeRequestBody(relayContext, objectNode);
            }
            return paramOverrideEngine.apply(relayContext, rootNode);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to build relay upstream body");
        }
    }

    private PreparedRelayRequest prepareRelayRequest(RelayContext relayContext, String channelKey) {
        return prepareRelayRequest(relayContext, channelKey, relayContext.getValidatedRequest().getRootNode());
    }

    private PreparedRelayRequest prepareRelayRequest(RelayContext relayContext,
                                                      String channelKey,
                                                      JsonNode requestBody) {
        RelayOverrideResult overrideResult = buildUpstreamBody(relayContext, requestBody);
        Map<String, String> headers = headerOverrideEngine.resolve(
                relayContext.getSelectedChannel().getHeaderOverride(),
                overrideResult.getRuntimeHeaders(),
                relayContext.getValidatedRequest().getRequestHeaders(),
                channelKey,
                false,
                overrideResult.isRuntimeHeadersFinal()
        );
        try {
            JsonNode filteredBody = channelRequestFieldFilter.filter(
                    relayContext.getSelectedChannel(), overrideResult.getRequestBody());
            return new PreparedRelayRequest(objectMapper.writeValueAsString(filteredBody), headers);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize relay upstream body");
        }
    }

    private void applyChannelHeaders(HttpHeaders headers, RelayContext relayContext) {
        applyChannelHeaders(headers, relayContext.getSelectedChannel());
        aliDashScopeCompatibleSupport.applyHeaders(headers, relayContext);
    }

    private void applyChannelHeaders(HttpHeaders headers, com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity selectedChannel) {
        String organization = selectedChannel.getOpenaiOrganization();
        if (organization != null && !organization.isBlank()) {
            headers.set("OpenAI-Organization", organization.trim());
        }
    }

    private void applyChannelHeaders(HttpRequest.Builder requestBuilder, RelayContext relayContext) {
        String organization = relayContext.getSelectedChannel().getOpenaiOrganization();
        if (organization != null && !organization.isBlank()) {
            requestBuilder.header("OpenAI-Organization", organization.trim());
        }
        aliDashScopeCompatibleSupport.applyHeaders(requestBuilder, relayContext);
    }

    private HttpHeaders toSpringHeaders(HttpResponse<?> upstreamResponse) {
        HttpHeaders httpHeaders = new HttpHeaders();
        upstreamResponse.headers().map().forEach((name, values) -> values.forEach(value -> httpHeaders.add(name, value)));
        return httpHeaders;
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private String readResponseBody(InputStream bodyStream) throws IOException {
        if (bodyStream == null) {
            return "";
        }
        return new String(bodyStream.readAllBytes(), StandardCharsets.UTF_8);
    }

    private boolean isEventStreamResponse(HttpHeaders headers) {
        String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        if (contentType == null || contentType.isBlank()) {
            return false;
        }
        try {
            return MediaType.parseMediaType(contentType).isCompatibleWith(MediaType.TEXT_EVENT_STREAM);
        } catch (InvalidMediaTypeException exception) {
            return false;
        }
    }

    private String buildUnexpectedContentTypeReason(HttpHeaders headers) {
        String contentType = headers.getFirst(HttpHeaders.CONTENT_TYPE);
        if (contentType == null || contentType.isBlank()) {
            return "upstream returned 2xx response without content-type for stream request";
        }
        return "upstream returned non-sse content-type for stream request: " + contentType;
    }

    private HttpHeaders filterRelayResponseHeaders(HttpHeaders upstreamHeaders) {
        HttpHeaders relayHeaders = new HttpHeaders();
        upstreamHeaders.forEach((headerName, headerValues) -> {
            if (!shouldPassthroughResponseHeader(headerName)) {
                return;
            }
            for (String headerValue : headerValues) {
                relayHeaders.add(headerName, headerValue);
            }
        });
        return relayHeaders;
    }

    private boolean shouldPassthroughResponseHeader(String headerName) {
        String normalizedHeaderName = headerName.toLowerCase(Locale.ROOT);
        if (RESPONSE_HEADER_ALLOWLIST.contains(normalizedHeaderName)) {
            return true;
        }
        if (LOCAL_REQUEST_ID_HEADER.equals(normalizedHeaderName)) {
            return false;
        }
        return hasHeaderPrefix(normalizedHeaderName, List.of("x-ratelimit-", "ratelimit-"));
    }

    private boolean hasHeaderPrefix(String headerName, List<String> prefixes) {
        for (String prefix : prefixes) {
            if (headerName.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private String resolveUpstreamRequestId(HttpHeaders headers) {
        String requestId = headers.getFirst(LOCAL_REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = headers.getFirst("x-oneapi-request-id");
        }
        if (requestId == null || requestId.isBlank()) {
            return null;
        }
        return requestId.trim();
    }

    private static class PreparedRelayRequest {

        private final String body;
        private final Map<String, String> headers;

        private PreparedRelayRequest(String body, Map<String, String> headers) {
            this.body = body;
            this.headers = headers;
        }

        public String getBody() {
            return body;
        }

        public Map<String, String> getHeaders() {
            return headers;
        }
    }
}
