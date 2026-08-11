package com.tingyao.ai.newapi.domain.auth.wechat.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.OAuthProviderException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.json.SsrfProtectedJsonClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** 通过配置的微信中转服务换取稳定身份标识。 */
@Component
public class WeChatIdentityClient {

    private static final Logger log = LoggerFactory.getLogger(WeChatIdentityClient.class);
    private static final String PROVIDER_NAME = "WeChat";

    private final OptionService optionService;
    private final SsrfProtectedJsonClient jsonClient;
    private final ObjectMapper objectMapper;

    public WeChatIdentityClient(OptionService optionService,
                                SsrfProtectedJsonClient jsonClient,
                                ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.jsonClient = jsonClient;
        this.objectMapper = objectMapper;
    }

    public String exchangeCode(String code) {
        if (code == null || code.isBlank()) {
            throw error(I18nMessageKeys.OAUTH_INVALID_CODE);
        }
        String serverAddress = read("WeChatServerAddress").trim();
        if (serverAddress.isEmpty()) {
            throw error(I18nMessageKeys.OAUTH_CONNECT_FAILED);
        }
        String requestUrl = stripTrailingSlash(serverAddress)
                + "/api/wechat/user?code="
                + URLEncoder.encode(code, StandardCharsets.UTF_8);
        Map<String, String> headers = authorizationHeaders(read("WeChatServerToken"));
        try {
            log.debug("WeChat identity exchange started");
            String responseBody = jsonClient.get(requestUrl, headers);
            JsonNode response = objectMapper.readTree(responseBody);
            if (!response.path("success").asBoolean(false)) {
                log.warn("WeChat identity relay rejected the authorization code");
                throw error(I18nMessageKeys.OAUTH_INVALID_CODE);
            }
            String wechatId = response.path("data").asText("").trim();
            if (wechatId.isEmpty()) {
                throw error(I18nMessageKeys.OAUTH_INVALID_CODE);
            }
            return wechatId;
        } catch (OAuthProviderException exception) {
            throw exception;
        } catch (Exception exception) {
            log.warn("WeChat identity exchange failed, reason={}", exception.getClass().getSimpleName());
            throw new OAuthProviderException(
                    I18nMessageKeys.OAUTH_CONNECT_FAILED,
                    parameters(),
                    exception
            );
        }
    }

    private Map<String, String> authorizationHeaders(String token) {
        if (token == null || token.isBlank()) {
            return Map.of();
        }
        return Map.of("Authorization", token);
    }

    private String read(String key) {
        return optionService.getValue(key).orElse("");
    }

    private String stripTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private OAuthProviderException error(String messageKey) {
        return new OAuthProviderException(messageKey, parameters());
    }

    private Map<String, Object> parameters() {
        return Map.of("Provider", PROVIDER_NAME);
    }
}
