package com.tingyao.ai.newapi.domain.relay.protocol.gemini.media;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.model.GeminiResolvedMedia;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 将本地编码或受控远程媒体转换为 Gemini inlineData。 */
@Component
public class GeminiMediaResolver {

    /** 远程媒体下载日志。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(GeminiMediaResolver.class);
    /** 单个媒体的内存上限，防止远程大文件耗尽堆空间。 */
    private static final int MAX_MEDIA_BYTES = 20 * 1024 * 1024;
    /** 单次媒体下载超时。 */
    private static final Duration DOWNLOAD_TIMEOUT = Duration.ofSeconds(30);
    /** Go Gemini 转换器允许的媒体类型。 */
    private static final Set<String> SUPPORTED_MIME_TYPES = Set.of(
            "application/pdf", "audio/mpeg", "audio/mp3", "audio/wav",
            "image/png", "image/jpeg", "image/jpg", "image/webp", "image/heic", "image/heif",
            "text/plain", "video/mov", "video/mpeg", "video/mp4", "video/mpg", "video/avi",
            "video/wmv", "video/mpegps", "video/flv"
    );

    private final SsrfProtectedRemoteContentClient remoteContentClient;

    public GeminiMediaResolver(SsrfProtectedRemoteContentClient remoteContentClient) {
        this.remoteContentClient = remoteContentClient;
    }

    public ObjectNode append(String reference, String explicitMimeType, ArrayNode parts) {
        GeminiResolvedMedia media = resolve(reference, explicitMimeType);
        ObjectNode part = parts.addObject();
        ObjectNode inlineData = part.putObject("inlineData");
        inlineData.put("mimeType", media.getMimeType());
        inlineData.put("data", media.getBase64Data());
        return part;
    }

    private GeminiResolvedMedia resolve(String reference, String explicitMimeType) {
        if (reference == null || reference.isBlank()) {
            throw invalidInput();
        }
        // data URL、远程 URL 与显式 MIME 的裸 Base64 分别处理。
        if (reference.startsWith("data:")) {
            return resolveDataUrl(reference);
        }
        if (reference.startsWith("http://") || reference.startsWith("https://")) {
            return download(reference);
        }
        String mimeType = normalizeMimeType(explicitMimeType);
        validateMimeType(mimeType);
        validateBase64(reference);
        return new GeminiResolvedMedia(mimeType, reference);
    }

    private GeminiResolvedMedia resolveDataUrl(String dataUrl) {
        int separator = dataUrl.indexOf(";base64,");
        if (separator <= "data:".length()) {
            throw invalidInput();
        }
        String mimeType = normalizeMimeType(dataUrl.substring("data:".length(), separator));
        String base64Data = dataUrl.substring(separator + ";base64,".length());
        validateMimeType(mimeType);
        validateBase64(base64Data);
        return new GeminiResolvedMedia(mimeType, base64Data);
    }

    private GeminiResolvedMedia download(String rawUrl) {
        String host = safeHost(rawUrl);
        LOGGER.info("Downloading Gemini media, host={}", host);
        try (RemoteContentResponse response = remoteContentClient.get(rawUrl, Map.of(), DOWNLOAD_TIMEOUT)) {
            if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
                LOGGER.warn("Gemini media download failed, host={}, status={}", host, response.getStatusCode());
                throw operationFailed();
            }
            String mimeType = normalizeMimeType(response.getContentType());
            validateMimeType(mimeType);
            // 多读一个字节即可判定超限，无需完整聚合未知大小响应。
            byte[] content = response.getBody().readNBytes(MAX_MEDIA_BYTES + 1);
            if (content.length > MAX_MEDIA_BYTES) {
                throw new I18nBusinessException(ErrorCode.PAYLOAD_TOO_LARGE,
                        I18nMessageKeys.COMMON_INVALID_INPUT);
            }
            LOGGER.info("Gemini media download completed, host={}, bytes={}", host, content.length);
            return new GeminiResolvedMedia(mimeType, Base64.getEncoder().encodeToString(content));
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Gemini media download failed, host={}", host, exception);
            throw operationFailed();
        }
    }

    private String normalizeMimeType(String value) {
        if (value == null) {
            return "";
        }
        int parameterStart = value.indexOf(';');
        String mimeType = parameterStart < 0 ? value : value.substring(0, parameterStart);
        return mimeType.trim().toLowerCase(Locale.ROOT);
    }

    private void validateMimeType(String mimeType) {
        if (!SUPPORTED_MIME_TYPES.contains(mimeType)) {
            throw invalidInput();
        }
    }

    private void validateBase64(String base64Data) {
        try {
            Base64.getDecoder().decode(base64Data);
        } catch (IllegalArgumentException exception) {
            throw invalidInput();
        }
    }

    private String safeHost(String rawUrl) {
        try {
            return URI.create(rawUrl).getHost();
        } catch (IllegalArgumentException exception) {
            return "invalid";
        }
    }

    private I18nBusinessException invalidInput() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.COMMON_INVALID_INPUT);
    }

    private I18nBusinessException operationFailed() {
        return new I18nBusinessException(ErrorCode.BAD_GATEWAY, I18nMessageKeys.COMMON_OPERATION_FAILED);
    }
}
