package com.tingyao.ai.newapi.domain.channel.ollama;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelResult;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelTarget;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaPullProgress;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.channel.OllamaModelOperationRequest;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 对齐 Go Ollama 模型拉取、删除和版本查询的渠道服务。 */
@Service
public class OllamaChannelService {

    private static final Logger log = LoggerFactory.getLogger(OllamaChannelService.class);

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelDefaultBaseUrlResolver baseUrlResolver;
    private final OllamaChannelRemoteClient remoteClient;
    private final ObjectMapper objectMapper;

    public OllamaChannelService(ChannelRepository channelRepository,
                                ChannelKeyCodec channelKeyCodec,
                                ChannelDefaultBaseUrlResolver baseUrlResolver,
                                OllamaChannelRemoteClient remoteClient,
                                ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.baseUrlResolver = baseUrlResolver;
        this.remoteClient = remoteClient;
        this.objectMapper = objectMapper;
    }

    public OllamaChannelResult validateModelOperation(OllamaModelOperationRequest request) {
        try {
            loadTarget(requiredChannelId(request));
            requiredModelName(request);
            return OllamaChannelResult.success(null, Map.of());
        } catch (I18nBusinessException exception) {
            return OllamaChannelResult.failure(exception.getErrorCode(), exception.getMessageKey());
        }
    }

    public OllamaChannelResult pullModel(OllamaModelOperationRequest request) {
        try {
            OllamaChannelTarget target = loadTarget(requiredChannelId(request));
            String modelName = requiredModelName(request);
            remoteClient.pullModel(target, modelName);
            log.info("Ollama model pull completed, channelId={}", target.getChannelId());
            return OllamaChannelResult.success(I18nMessageKeys.CHANNEL_OLLAMA_PULL_SUCCESS,
                    Map.of("Model", modelName));
        } catch (I18nBusinessException exception) {
            return OllamaChannelResult.failure(exception.getErrorCode(), exception.getMessageKey());
        } catch (IOException exception) {
            log.warn("Ollama model pull failed, channelId={}", channelIdOf(request));
            return OllamaChannelResult.failure(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.CHANNEL_OLLAMA_PULL_FAILED);
        }
    }

    /** 拉取进度只转发 Go 定义的字段，忽略上游的扩展数据。 */
    public OllamaChannelResult pullModelStream(OllamaModelOperationRequest request, Consumer<String> progressSink) {
        try {
            OllamaChannelTarget target = loadTarget(requiredChannelId(request));
            String modelName = requiredModelName(request);
            boolean successful = forwardPullProgress(target, modelName, progressSink);
            if (!successful) {
                return OllamaChannelResult.failure(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.CHANNEL_OLLAMA_PULL_FAILED);
            }
            log.info("Ollama model stream pull completed, channelId={}", target.getChannelId());
            return OllamaChannelResult.success(I18nMessageKeys.CHANNEL_OLLAMA_PULL_SUCCESS,
                    Map.of("Model", modelName));
        } catch (I18nBusinessException exception) {
            return OllamaChannelResult.failure(exception.getErrorCode(), exception.getMessageKey());
        } catch (IOException exception) {
            log.warn("Ollama model stream pull failed, channelId={}", channelIdOf(request));
            return OllamaChannelResult.failure(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.CHANNEL_OLLAMA_PULL_FAILED);
        }
    }

    public OllamaChannelResult deleteModel(OllamaModelOperationRequest request) {
        try {
            OllamaChannelTarget target = loadTarget(requiredChannelId(request));
            String modelName = requiredModelName(request);
            remoteClient.deleteModel(target, modelName);
            log.info("Ollama model delete completed, channelId={}", target.getChannelId());
            return OllamaChannelResult.success(I18nMessageKeys.CHANNEL_OLLAMA_DELETE_SUCCESS,
                    Map.of("Model", modelName));
        } catch (I18nBusinessException exception) {
            return OllamaChannelResult.failure(exception.getErrorCode(), exception.getMessageKey());
        } catch (IOException exception) {
            log.warn("Ollama model delete failed, channelId={}", channelIdOf(request));
            return OllamaChannelResult.failure(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.CHANNEL_OLLAMA_DELETE_FAILED);
        }
    }

    public OllamaChannelResult fetchVersion(Integer channelId) {
        try {
            OllamaChannelTarget target = loadTarget(requirePositiveChannelId(channelId));
            String version = remoteClient.fetchVersion(target);
            log.info("Ollama version request completed, channelId={}", target.getChannelId());
            return OllamaChannelResult.versionSuccess(version);
        } catch (I18nBusinessException exception) {
            return OllamaChannelResult.failure(exception.getErrorCode(), exception.getMessageKey());
        } catch (IOException exception) {
            log.warn("Ollama version request failed, channelId={}", channelId);
            return OllamaChannelResult.failure(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.CHANNEL_OLLAMA_VERSION_FAILED);
        }
    }

    private boolean forwardPullProgress(OllamaChannelTarget target, String modelName, Consumer<String> progressSink)
            throws IOException {
        try (RemoteContentResponse response = remoteClient.openPullStream(target, modelName);
             BufferedReader reader = new BufferedReader(new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                OllamaPullProgress progress = parseProgress(line);
                if (progress == null) {
                    continue;
                }
                progressSink.accept(objectMapper.writeValueAsString(progress));
                if ("error".equalsIgnoreCase(progress.getStatus())) {
                    return false;
                }
                if ("success".equalsIgnoreCase(progress.getStatus())) {
                    return true;
                }
            }
            return false;
        }
    }

    private OllamaPullProgress parseProgress(String line) {
        try {
            return objectMapper.readValue(line, OllamaPullProgress.class);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }

    private OllamaChannelTarget loadTarget(Integer channelId) {
        ChannelEntity channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new I18nBusinessException(ErrorCode.NOT_FOUND, I18nMessageKeys.CHANNEL_NOT_EXISTS));
        if (!Integer.valueOf(ChannelConstants.TYPE_OLLAMA).equals(channel.getType())) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_OLLAMA_UNSUPPORTED);
        }
        String baseUrl = baseUrlResolver.resolve(channel.getBaseUrl(), channel.getType());
        if (baseUrl.isBlank()) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_OLLAMA_BASE_URL_REQUIRED);
        }
        return new OllamaChannelTarget(channelId, baseUrl, firstKey(channelKeyCodec.decode(channel)));
    }

    private Integer requiredChannelId(OllamaModelOperationRequest request) {
        return requirePositiveChannelId(request == null ? null : request.getChannelId());
    }

    private Integer requirePositiveChannelId(Integer channelId) {
        if (channelId == null || channelId <= 0) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_OLLAMA_REQUEST_REQUIRED);
        }
        return channelId;
    }

    private String requiredModelName(OllamaModelOperationRequest request) {
        if (request == null || request.getModelName() == null || request.getModelName().isBlank()) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.CHANNEL_OLLAMA_REQUEST_REQUIRED);
        }
        return request.getModelName().trim();
    }

    private String firstKey(String rawKey) {
        return rawKey.split("\\R", -1)[0];
    }

    private Integer channelIdOf(OllamaModelOperationRequest request) {
        return request == null ? null : request.getChannelId();
    }
}
