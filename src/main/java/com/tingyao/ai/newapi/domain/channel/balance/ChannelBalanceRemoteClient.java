package com.tingyao.ai.newapi.domain.channel.balance;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 受 SSRF 保护的渠道余额上游读取器。 */
@Component
public class ChannelBalanceRemoteClient {

    private static final int MAX_ATTEMPTS = 3;
    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(15);

    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final ObjectMapper objectMapper;

    public ChannelBalanceRemoteClient(SsrfProtectedRemoteContentClient remoteContentClient,
                                      ObjectMapper objectMapper) {
        this.remoteContentClient = remoteContentClient;
        this.objectMapper = objectMapper;
    }

    /** 非 200 响应、超时和读取失败最多重试三次，不记录认证信息。 */
    public JsonNode getJson(String url, Map<String, String> headers) throws IOException {
        IOException lastException = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try (RemoteContentResponse response = remoteContentClient.get(url, headers, RESPONSE_TIMEOUT)) {
                if (response.getStatusCode() != 200) {
                    throw new IOException("Balance upstream returned HTTP " + response.getStatusCode());
                }
                byte[] body = response.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
                if (body.length > MAX_RESPONSE_BYTES) {
                    throw new IOException("Balance upstream response exceeds size limit");
                }
                return objectMapper.readTree(body);
            } catch (IOException exception) {
                lastException = exception;
            }
        }
        throw lastException == null ? new IOException("Balance upstream request failed") : lastException;
    }
}
