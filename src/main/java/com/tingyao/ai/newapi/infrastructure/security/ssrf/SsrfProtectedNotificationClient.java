package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.io.IOException;
import java.net.URI;
import java.util.Map;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.ContentType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Webhook、Bark、Gotify 等通知通道使用的受控出站客户端。 */
@Component
public class SsrfProtectedNotificationClient {

    private static final int MAX_REDIRECTS = 10;

    private final SsrfUrlPolicy ssrfUrlPolicy;
    private final CloseableHttpClient httpClient;

    @Autowired
    public SsrfProtectedNotificationClient(SsrfUrlPolicy ssrfUrlPolicy,
                                           SsrfProtectedDnsResolver ssrfProtectedDnsResolver) {
        this(ssrfUrlPolicy, SsrfProtectedHttpClientFactory.create(ssrfProtectedDnsResolver));
    }

    SsrfProtectedNotificationClient(SsrfUrlPolicy ssrfUrlPolicy, CloseableHttpClient httpClient) {
        this.ssrfUrlPolicy = ssrfUrlPolicy;
        this.httpClient = httpClient;
    }

    /** 发送不带请求体的通知请求。 */
    public void get(String rawUrl, Map<String, String> headers) throws IOException {
        execute(rawUrl, headers, null, false);
    }

    /** 发送 JSON 负载通知请求。 */
    public void post(String rawUrl, Map<String, String> headers, byte[] requestBody) throws IOException {
        execute(rawUrl, headers, requestBody, true);
    }

    private void execute(String rawUrl, Map<String, String> headers, byte[] requestBody, boolean post)
            throws IOException {
        // 在建立任何网络连接前校验首个目标地址。
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        boolean usePost = post;
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            try (CloseableHttpResponse response = httpClient.execute(
                    buildRequest(currentUri, headers, requestBody, usePost))) {
                int statusCode = response.getCode();
                // 通知协议只将 2xx 视为投递成功。
                if (isSuccess(statusCode)) {
                    return;
                }
                if (!isRedirect(statusCode)) {
                    throw new IOException("Notification endpoint returned status code: " + statusCode);
                }
                currentUri = resolveRedirectUri(currentUri, response);
                // Go 的 http.Client 在 301、302、303 后将 POST 改为 GET。
                usePost = usePost && preservesPostMethod(statusCode);
            }
        }
        throw new IOException("Too many redirects");
    }

    private HttpUriRequestBase buildRequest(URI uri,
                                            Map<String, String> headers,
                                            byte[] requestBody,
                                            boolean usePost) {
        HttpUriRequestBase request = usePost ? new HttpPost(uri) : new HttpGet(uri);
        if (usePost) {
            byte[] body = requestBody == null ? new byte[0] : requestBody;
            ((HttpPost) request).setEntity(new ByteArrayEntity(body, ContentType.APPLICATION_JSON));
        }
        if (headers != null) {
            // 跳过空请求头，避免将不完整的用户配置发往第三方端点。
            headers.forEach((name, value) -> {
                if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                    request.setHeader(name, value);
                }
            });
        }
        return request;
    }

    private URI resolveRedirectUri(URI currentUri, CloseableHttpResponse response) throws IOException {
        Header location = response.getFirstHeader("Location");
        if (location == null || location.getValue() == null || location.getValue().isBlank()) {
            throw new IOException("Redirect response has no Location header");
        }
        // 每一次跳转都经过策略校验，避免通过 Location 绕过 SSRF 防护。
        return ssrfUrlPolicy.validate(currentUri.resolve(location.getValue()).toString());
    }

    private boolean isSuccess(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    private boolean isRedirect(int statusCode) {
        return statusCode == 301 || statusCode == 302 || statusCode == 303 || statusCode == 307 || statusCode == 308;
    }

    private boolean preservesPostMethod(int statusCode) {
        return statusCode == 307 || statusCode == 308;
    }
}
