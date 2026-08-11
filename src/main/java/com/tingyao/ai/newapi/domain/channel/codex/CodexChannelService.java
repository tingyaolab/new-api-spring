package com.tingyao.ai.newapi.domain.channel.codex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.domain.channel.ChannelDefaultBaseUrlResolver;
import com.tingyao.ai.newapi.domain.channel.codex.enums.CodexWhamOperation;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexChannelResult;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthCredential;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthToken;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexWhamResponse;
import com.tingyao.ai.newapi.domain.relay.helper.ChannelKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 编排 Codex 渠道凭证刷新和 WHAM 用量管理。 */
@Service
public class CodexChannelService {

    private static final Logger log = LoggerFactory.getLogger(CodexChannelService.class);
    private static final String CODEX_OAUTH_TOKEN_URL = "https://auth.openai.com/oauth/token";
    private static final String CODEX_OAUTH_CLIENT_ID = "app_EMoamEEZ73f0CkXaXp7hrann";
    private static final String CODEX_AUTH_CLAIM = "https://api.openai.com/auth";
    private static final Duration REFRESH_TIMEOUT = Duration.ofSeconds(10);

    private final ChannelRepository channelRepository;
    private final ChannelKeyCodec channelKeyCodec;
    private final ChannelDefaultBaseUrlResolver baseUrlResolver;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final CodexWhamRemoteClient whamRemoteClient;
    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final ObjectMapper objectMapper;

    public CodexChannelService(ChannelRepository channelRepository,
                               ChannelKeyCodec channelKeyCodec,
                               ChannelDefaultBaseUrlResolver baseUrlResolver,
                               ChannelCacheRefreshService channelCacheRefreshService,
                               CodexWhamRemoteClient whamRemoteClient,
                               SsrfProtectedRemoteContentClient remoteContentClient,
                               ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyCodec = channelKeyCodec;
        this.baseUrlResolver = baseUrlResolver;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.whamRemoteClient = whamRemoteClient;
        this.remoteContentClient = remoteContentClient;
        this.objectMapper = objectMapper;
    }

    public CodexChannelResult refreshCredential(Integer channelId) {
        ChannelEntity channel = loadChannel(channelId);
        if (channel == null || ChannelConstants.TYPE_CODEX != defaultInt(channel.getType())) {
            return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_CODEX_REFRESH_FAILED);
        }
        try {
            CodexOAuthCredential credential = parseCredential(channel);
            refreshCredential(channel, credential, true);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("expires_at", credential.getExpired());
            data.put("last_refresh", credential.getLastRefresh());
            data.put("account_id", credential.getAccountId());
            data.put("email", credential.getEmail());
            data.put("channel_id", channel.getId());
            data.put("channel_type", channel.getType());
            data.put("channel_name", channel.getName());
            return CodexChannelResult.success(data);
        } catch (IOException | RuntimeException exception) {
            log.warn("Codex credential refresh failed, channelId={}", channelId);
            return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_CODEX_REFRESH_FAILED);
        }
    }

    public CodexChannelResult manageUsage(Integer channelId, CodexWhamOperation operation) {
        ChannelEntity channel = loadChannel(channelId);
        if (channel == null) {
            return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_NOT_EXISTS);
        }
        if (ChannelConstants.TYPE_CODEX != defaultInt(channel.getType())) {
            return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_CODEX_NOT_SUPPORTED);
        }
        if (isMultiKey(channel)) {
            return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_CODEX_MULTI_KEY_UNSUPPORTED);
        }
        try {
            CodexOAuthCredential credential = parseCredential(channel);
            if (isBlank(credential.getAccessToken()) || isBlank(credential.getAccountId())) {
                return CodexChannelResult.failure(I18nMessageKeys.CHANNEL_CODEX_CREDENTIAL_INVALID);
            }
            CodexWhamResponse response = executeWhamRequest(channel, credential, operation);
            if (isUnauthorized(response) && !isBlank(credential.getRefreshToken())) {
                refreshCredential(channel, credential, true);
                response = executeWhamRequest(channel, credential, operation);
            }
            return CodexChannelResult.upstream(response.getStatusCode(), response.getData());
        } catch (IOException | RuntimeException exception) {
            log.warn("Codex WHAM request failed, channelId={}, operation={}", channelId, operation);
            return CodexChannelResult.failure(failureKey(operation));
        }
    }

    private ChannelEntity loadChannel(Integer channelId) {
        if (channelId == null) {
            return null;
        }
        return channelRepository.findById(channelId)
                .orElse(null);
    }

    private CodexOAuthCredential parseCredential(ChannelEntity channel) throws IOException {
        String rawKey = channelKeyCodec.decode(channel);
        if (rawKey == null || rawKey.isBlank()) {
            throw new IOException("Codex OAuth credential is empty");
        }
        CodexOAuthCredential credential = objectMapper.readValue(rawKey, CodexOAuthCredential.class);
        if (credential == null) {
            throw new IOException("Codex OAuth credential is invalid");
        }
        return credential;
    }

    private CodexWhamResponse executeWhamRequest(ChannelEntity channel, CodexOAuthCredential credential,
                                                  CodexWhamOperation operation) throws IOException {
        String baseUrl = baseUrlResolver.resolve(channel.getBaseUrl(), channel.getType());
        return whamRemoteClient.execute(baseUrl, resolveProxy(channel), credential, operation);
    }

    /** 刷新成功后立即写回密钥并刷新渠道缓存，确保后续中继使用新凭证。 */
    boolean refreshCredentialForAutoRefresh(ChannelEntity channel) {
        if (channel == null || ChannelConstants.TYPE_CODEX != defaultInt(channel.getType())) {
            return false;
        }
        try {
            refreshCredential(channel, parseCredential(channel), false);
            return true;
        } catch (IOException | RuntimeException exception) {
            log.warn("Codex credential auto-refresh failed, channelId={}, reason={}",
                    channel.getId(), exception.getMessage());
            return false;
        }
    }

    private void refreshCredential(ChannelEntity channel,
                                   CodexOAuthCredential credential,
                                   boolean refreshChannelCache) throws IOException {
        if (isBlank(credential.getRefreshToken())) {
            throw new IOException("Codex refresh token is required");
        }
        byte[] requestBody = buildRefreshRequestBody(credential.getRefreshToken());
        Map<String, String> headers = Map.of(
                "Content-Type", "application/x-www-form-urlencoded",
                "Accept", "application/json"
        );
        CodexOAuthToken token;
        try (RemoteContentResponse response = remoteContentClient.post(
                CODEX_OAUTH_TOKEN_URL, headers, requestBody, resolveProxy(channel), REFRESH_TIMEOUT)) {
            token = readRefreshResponse(response);
        }
        credential.setAccessToken(token.getAccessToken());
        credential.setRefreshToken(token.getRefreshToken());
        credential.setLastRefresh(Instant.now().toString());
        credential.setExpired(Instant.now().plusSeconds(token.getExpiresIn()).toString());
        if (isBlank(credential.getType())) {
            credential.setType("codex");
        }
        enrichCredentialFromAccessToken(credential);
        channelKeyCodec.replace(channel, objectMapper.writeValueAsString(credential));
        channelRepository.updateKey(channel);
        if (refreshChannelCache) {
            channelCacheRefreshService.refresh();
        }
    }

    private byte[] buildRefreshRequestBody(String refreshToken) {
        String form = "grant_type=refresh_token&refresh_token=" + encodeFormValue(refreshToken)
                + "&client_id=" + encodeFormValue(CODEX_OAUTH_CLIENT_ID);
        return form.getBytes(StandardCharsets.UTF_8);
    }

    private CodexOAuthToken readRefreshResponse(RemoteContentResponse response) throws IOException {
        byte[] body = response.getBody().readNBytes(1024 * 1024 + 1);
        if (body.length > 1024 * 1024 || response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
            throw new IOException("Codex OAuth refresh failed");
        }
        JsonNode payload = objectMapper.readTree(body);
        String accessToken = payload.path("access_token").asText("").trim();
        String refreshToken = payload.path("refresh_token").asText("").trim();
        long expiresIn = payload.path("expires_in").asLong(0);
        if (accessToken.isBlank() || refreshToken.isBlank() || expiresIn <= 0) {
            throw new IOException("Codex OAuth refresh response is invalid");
        }
        return new CodexOAuthToken(accessToken, refreshToken, expiresIn);
    }

    private void enrichCredentialFromAccessToken(CodexOAuthCredential credential) {
        try {
            String[] sections = credential.getAccessToken().split("\\.");
            if (sections.length != 3) {
                return;
            }
            JsonNode claims = objectMapper.readTree(Base64.getUrlDecoder().decode(sections[1]));
            if (isBlank(credential.getAccountId())) {
                credential.setAccountId(claims.path(CODEX_AUTH_CLAIM).path("chatgpt_account_id").asText("").trim());
            }
            if (isBlank(credential.getEmail())) {
                credential.setEmail(claims.path("email").asText("").trim());
            }
        } catch (IllegalArgumentException | IOException exception) {
            // JWT 中缺少可选字段不影响已成功的 OAuth 刷新。
        }
    }

    private boolean isMultiKey(ChannelEntity channel) {
        try {
            return objectMapper.readTree(channel.getChannelInfo()).path("is_multi_key").asBoolean(false);
        } catch (IOException | RuntimeException exception) {
            return false;
        }
    }

    private String resolveProxy(ChannelEntity channel) {
        try {
            return objectMapper.readTree(channel.getSetting()).path("proxy").asText("").trim();
        } catch (IOException | RuntimeException exception) {
            return "";
        }
    }

    private boolean isUnauthorized(CodexWhamResponse response) {
        return response.getStatusCode() == 401 || response.getStatusCode() == 403;
    }

    private String failureKey(CodexWhamOperation operation) {
        return operation == CodexWhamOperation.RESET_USAGE
                ? I18nMessageKeys.CHANNEL_CODEX_USAGE_RESET_FAILED
                : I18nMessageKeys.CHANNEL_CODEX_USAGE_FETCH_FAILED;
    }

    private String encodeFormValue(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private int defaultInt(Integer value) {
        return value == null ? -1 : value;
    }

}
