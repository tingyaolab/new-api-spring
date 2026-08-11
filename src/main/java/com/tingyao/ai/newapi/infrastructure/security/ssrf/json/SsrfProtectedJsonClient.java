package com.tingyao.ai.newapi.infrastructure.security.ssrf.json;

import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedDnsResolver;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedHttpClientFactory;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfUrlPolicy;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.Header;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/** 面向小型 JSON 响应的 SSRF 安全 HTTP 客户端。 */
@Component
public class SsrfProtectedJsonClient {

    private static final int MAX_REDIRECTS = 5;
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;

    private final SsrfUrlPolicy ssrfUrlPolicy;
    private final CloseableHttpClient httpClient;

    @Autowired
    public SsrfProtectedJsonClient(SsrfUrlPolicy ssrfUrlPolicy,
                                   SsrfProtectedDnsResolver dnsResolver) {
        this(ssrfUrlPolicy, SsrfProtectedHttpClientFactory.create(dnsResolver, Duration.ofSeconds(5)));
    }

    SsrfProtectedJsonClient(SsrfUrlPolicy ssrfUrlPolicy, CloseableHttpClient httpClient) {
        this.ssrfUrlPolicy = ssrfUrlPolicy;
        this.httpClient = httpClient;
    }

    /** 每次跳转都重新校验 URL，并限制响应体，避免中转服务耗尽内存。 */
    public String get(String rawUrl, Map<String, String> headers) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            try (CloseableHttpResponse response = httpClient.execute(buildRequest(currentUri, headers))) {
                if (isRedirect(response.getCode())) {
                    currentUri = resolveRedirect(currentUri, response);
                    continue;
                }
                if (response.getCode() < 200 || response.getCode() >= 300) {
                    throw new IOException("JSON endpoint returned HTTP " + response.getCode());
                }
                return readLimited(response);
            }
        }
        throw new IOException("Too many redirects");
    }

    private HttpGet buildRequest(URI uri, Map<String, String> headers) {
        HttpGet request = new HttpGet(uri);
        request.setHeader("Accept", "application/json");
        if (headers != null) {
            headers.forEach((name, value) -> {
                if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                    request.setHeader(name, value);
                }
            });
        }
        return request;
    }

    private String readLimited(CloseableHttpResponse response) throws IOException {
        if (response.getEntity() == null) {
            return "";
        }
        try (InputStream inputStream = response.getEntity().getContent();
             ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = inputStream.read(buffer)) >= 0) {
                total += read;
                if (total > MAX_RESPONSE_BYTES) {
                    throw new IOException("JSON response exceeds size limit");
                }
                outputStream.write(buffer, 0, read);
            }
            return outputStream.toString(StandardCharsets.UTF_8);
        }
    }

    private URI resolveRedirect(URI currentUri, CloseableHttpResponse response) throws IOException {
        Header location = response.getFirstHeader("Location");
        if (location == null || location.getValue() == null || location.getValue().isBlank()) {
            throw new IOException("Redirect response has no Location header");
        }
        URI redirectUri = ssrfUrlPolicy.validate(currentUri.resolve(location.getValue()).toString());
        // 认证头会随跳转保留，因此只允许同源跳转，避免凭据泄露给其他主机。
        if (!isSameOrigin(currentUri, redirectUri)) {
            throw new IOException("Cross-origin redirect is not allowed for JSON endpoint");
        }
        return redirectUri;
    }

    private boolean isSameOrigin(URI first, URI second) {
        return first.getScheme().equalsIgnoreCase(second.getScheme())
                && first.getHost().equalsIgnoreCase(second.getHost())
                && effectivePort(first) == effectivePort(second);
    }

    private int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private boolean isRedirect(int statusCode) {
        return statusCode == 301 || statusCode == 302 || statusCode == 303
                || statusCode == 307 || statusCode == 308;
    }
}
