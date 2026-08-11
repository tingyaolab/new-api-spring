package com.tingyao.ai.newapi.domain.channel.codex;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.codex.enums.CodexWhamOperation;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexOAuthCredential;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexWhamResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** 通过 SSRF 防护客户端访问 Codex WHAM 用量接口。 */
@Component
public class CodexWhamRemoteClient {

    private static final int MAX_RESPONSE_BYTES = 1024 * 1024;
    private static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(15);

    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final ObjectMapper objectMapper;

    public CodexWhamRemoteClient(SsrfProtectedRemoteContentClient remoteContentClient,
                                 ObjectMapper objectMapper) {
        this.remoteContentClient = remoteContentClient;
        this.objectMapper = objectMapper;
    }

    public CodexWhamResponse execute(String baseUrl, String proxy, CodexOAuthCredential credential,
                                     CodexWhamOperation operation) throws IOException {
        String url = normalizeBaseUrl(baseUrl) + operation.getPath();
        Map<String, String> headers = requestHeaders(credential);
        try (RemoteContentResponse response = executeRequest(url, proxy, headers, operation)) {
            byte[] body = response.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
            if (body.length > MAX_RESPONSE_BYTES) {
                throw new IOException("Codex WHAM response exceeds size limit");
            }
            return new CodexWhamResponse(response.getStatusCode(), parsePayload(body));
        }
    }

    private RemoteContentResponse executeRequest(String url, String proxy, Map<String, String> headers,
                                                 CodexWhamOperation operation) throws IOException {
        if (!operation.isPost()) {
            return remoteContentClient.get(url, headers, proxy, RESPONSE_TIMEOUT);
        }
        Map<String, String> requestData = new LinkedHashMap<>();
        requestData.put("redeem_request_id", UUID.randomUUID().toString());
        byte[] requestBody = objectMapper.writeValueAsBytes(requestData);
        headers.put("Content-Type", "application/json");
        return remoteContentClient.post(url, headers, requestBody, proxy, RESPONSE_TIMEOUT);
    }

    private Map<String, String> requestHeaders(CodexOAuthCredential credential) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + credential.getAccessToken().trim());
        headers.put("chatgpt-account-id", credential.getAccountId().trim());
        headers.put("Accept", "application/json");
        headers.put("originator", "codex_cli_rs");
        return headers;
    }

    private Object parsePayload(byte[] body) {
        try {
            JsonNode payload = objectMapper.readTree(body);
            return payload == null ? "" : payload;
        } catch (IOException exception) {
            return new String(body, java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    private String normalizeBaseUrl(String baseUrl) throws IOException {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IOException("Codex base URL is empty");
        }
        String value = baseUrl.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
