package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.net.URI;
import java.time.Duration;
import org.apache.hc.client5.http.auth.AuthScope;
import org.apache.hc.client5.http.auth.UsernamePasswordCredentials;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.auth.BasicCredentialsProvider;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.util.Timeout;

/** 集中创建使用受控 DNS 解析器的出站 HTTP 客户端。 */
public final class SsrfProtectedHttpClientFactory {

    private SsrfProtectedHttpClientFactory() {
    }

    static CloseableHttpClient create(SsrfProtectedDnsResolver dnsResolver) {
        return create(dnsResolver, Duration.ofSeconds(60));
    }

    public static CloseableHttpClient create(SsrfProtectedDnsResolver dnsResolver, Duration responseTimeout) {
        // 禁止客户端自动跳转，由调用方校验每一个重定向目标。
        return HttpClients.custom()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .setDnsResolver(dnsResolver)
                        .build())
                .setDefaultRequestConfig(requestConfig(responseTimeout))
                .disableRedirectHandling()
                .build();
    }

    /** HTTP/HTTPS 渠道代理通过代理端建立连接，目标地址仍由调用方预先校验。 */
    static CloseableHttpClient createProxy(URI proxyUri) {
        HttpHost proxyHost = HttpHost.create(proxyUri);
        BasicCredentialsProvider credentialsProvider = new BasicCredentialsProvider();
        String userInfo = proxyUri.getUserInfo();
        if (userInfo != null && !userInfo.isBlank()) {
            String[] credentials = userInfo.split(":", 2);
            String username = credentials[0];
            String password = credentials.length == 2 ? credentials[1] : "";
            credentialsProvider.setCredentials(new AuthScope(proxyHost),
                    new UsernamePasswordCredentials(username, password.toCharArray()));
        }
        return HttpClients.custom()
                .setProxy(proxyHost)
                .setDefaultCredentialsProvider(credentialsProvider)
                .setDefaultRequestConfig(requestConfig(Duration.ofSeconds(60)))
                .disableRedirectHandling()
                .build();
    }

    private static RequestConfig requestConfig(Duration responseTimeout) {
        return RequestConfig.custom()
                .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                .setResponseTimeout(Timeout.ofMilliseconds(Math.max(1L, responseTimeout.toMillis())))
                .build();
    }
}
