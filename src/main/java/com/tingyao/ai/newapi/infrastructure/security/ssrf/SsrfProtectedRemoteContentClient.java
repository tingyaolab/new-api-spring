package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.infrastructure.security.ssrf.proxy.RemoteContentProxy;
import java.io.IOException;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.util.ReferenceCountUtil;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpDelete;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.netty.http.client.HttpClient;
import reactor.netty.transport.ProxyProvider;

/** 仅供任意远程内容下载使用的 HTTP 客户端，连接时强制复用 SSRF DNS 校验。 */
@Component
public class SsrfProtectedRemoteContentClient {

    private static final int MAX_REDIRECTS = 10;

    private final SsrfUrlPolicy ssrfUrlPolicy;
    private final CloseableHttpClient httpClient;

    @Autowired
    public SsrfProtectedRemoteContentClient(SsrfUrlPolicy ssrfUrlPolicy,
                                            SsrfProtectedDnsResolver ssrfProtectedDnsResolver) {
        this(ssrfUrlPolicy, SsrfProtectedHttpClientFactory.create(ssrfProtectedDnsResolver));
    }

    SsrfProtectedRemoteContentClient(SsrfUrlPolicy ssrfUrlPolicy, CloseableHttpClient httpClient) {
        this.ssrfUrlPolicy = ssrfUrlPolicy;
        this.httpClient = httpClient;
    }

    /** 下载 GET 内容；每一次跳转都重新做 URL 校验，避免重定向绕过策略。 */
    public RemoteContentResponse get(String rawUrl) throws IOException {
        return get(rawUrl, Map.of());
    }

    /** 下载内容时允许传入渠道认证头；重定向链路保持同一请求认证语义。 */
    public RemoteContentResponse get(String rawUrl, Map<String, String> headers) throws IOException {
        return get(rawUrl, headers, (Duration) null);
    }

    /** 下载内容时允许调用方为单次请求收紧响应超时。 */
    public RemoteContentResponse get(String rawUrl, Map<String, String> headers, Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            CloseableHttpResponse response = httpClient.execute(buildGetRequest(currentUri, headers, responseTimeout));
            if (!isRedirect(response.getCode())) {
                return new RemoteContentResponse(response);
            }
            try {
                currentUri = resolveRedirectUri(currentUri, response);
            } finally {
                response.close();
            }
        }
        throw new IOException("Too many redirects");
    }

    /** 渠道代理下载仍在每次请求与跳转前校验目标 URL。 */
    public RemoteContentResponse get(String rawUrl, Map<String, String> headers, String rawProxy) throws IOException {
        return get(rawUrl, headers, rawProxy, null);
    }

    /** 渠道代理下载可为单次请求收紧响应超时。 */
    public RemoteContentResponse get(String rawUrl, Map<String, String> headers, String rawProxy,
                                     Duration responseTimeout) throws IOException {
        if (rawProxy == null || rawProxy.isBlank()) {
            return get(rawUrl, headers, responseTimeout);
        }
        RemoteContentProxy proxy = RemoteContentProxy.parse(rawProxy);
        if (proxy.getType() == RemoteContentProxy.Type.HTTP) {
            return getWithHttpProxy(rawUrl, headers, proxy, responseTimeout);
        }
        return getWithSocksProxy(rawUrl, headers, proxy, responseTimeout);
    }

    /** 发送带请求体的受保护请求，适用于需要渠道代理的上游管理操作。 */
    public RemoteContentResponse post(String rawUrl, Map<String, String> headers, byte[] requestBody,
                                      String rawProxy, Duration responseTimeout) throws IOException {
        if (rawProxy == null || rawProxy.isBlank()) {
            return postDirect(rawUrl, headers, requestBody, responseTimeout);
        }
        RemoteContentProxy proxy = RemoteContentProxy.parse(rawProxy);
        if (proxy.getType() == RemoteContentProxy.Type.HTTP) {
            return postWithHttpProxy(rawUrl, headers, requestBody, proxy, responseTimeout);
        }
        return postWithSocksProxy(rawUrl, headers, requestBody, proxy, responseTimeout);
    }

    /** 发送不带响应体的受保护删除请求，适用于本地模型等渠道管理操作。 */
    public RemoteContentResponse delete(String rawUrl, Map<String, String> headers, byte[] requestBody,
                                        Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            CloseableHttpResponse response = httpClient.execute(
                    buildDeleteRequest(currentUri, headers, requestBody, responseTimeout));
            if (!isRedirect(response.getCode())) {
                return new RemoteContentResponse(response);
            }
            try {
                currentUri = resolveRedirectUri(currentUri, response);
            } finally {
                response.close();
            }
        }
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse getWithHttpProxy(String rawUrl, Map<String, String> headers,
                                                    RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        CloseableHttpClient proxyClient = SsrfProtectedHttpClientFactory.createProxy(proxy.getUri());
        try {
            for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
                CloseableHttpResponse response = proxyClient.execute(buildGetRequest(currentUri, headers, responseTimeout));
                if (!isRedirect(response.getCode())) {
                    return new RemoteContentResponse(response, proxyClient);
                }
                try {
                    currentUri = resolveRedirectUri(currentUri, response);
                } finally {
                    response.close();
                }
            }
        } catch (IOException | RuntimeException exception) {
            proxyClient.close();
            throw exception;
        }
        proxyClient.close();
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse getWithSocksProxy(String rawUrl, Map<String, String> headers,
                                                     RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            RemoteContentResponse response = executeSocksRequest(currentUri, headers, proxy, responseTimeout);
            if (!isRedirect(response.getStatusCode())) {
                return response;
            }
            try {
                currentUri = resolveRedirectUri(currentUri, response);
            } finally {
                response.close();
            }
        }
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse postDirect(String rawUrl, Map<String, String> headers, byte[] requestBody,
                                             Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            CloseableHttpResponse response = httpClient.execute(buildPostRequest(currentUri, headers, requestBody, responseTimeout));
            if (!isRedirect(response.getCode())) {
                return new RemoteContentResponse(response);
            }
            try {
                currentUri = resolveRedirectUri(currentUri, response);
            } finally {
                response.close();
            }
        }
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse postWithHttpProxy(String rawUrl, Map<String, String> headers, byte[] requestBody,
                                                     RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        CloseableHttpClient proxyClient = SsrfProtectedHttpClientFactory.createProxy(proxy.getUri());
        try {
            for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
                CloseableHttpResponse response = proxyClient.execute(buildPostRequest(currentUri, headers, requestBody, responseTimeout));
                if (!isRedirect(response.getCode())) {
                    return new RemoteContentResponse(response, proxyClient);
                }
                try {
                    currentUri = resolveRedirectUri(currentUri, response);
                } finally {
                    response.close();
                }
            }
        } catch (IOException | RuntimeException exception) {
            proxyClient.close();
            throw exception;
        }
        proxyClient.close();
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse postWithSocksProxy(String rawUrl, Map<String, String> headers, byte[] requestBody,
                                                      RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        URI currentUri = ssrfUrlPolicy.validate(rawUrl);
        for (int redirectCount = 0; redirectCount <= MAX_REDIRECTS; redirectCount++) {
            RemoteContentResponse response = executeSocksPostRequest(currentUri, headers, requestBody, proxy, responseTimeout);
            if (!isRedirect(response.getStatusCode())) {
                return response;
            }
            try {
                currentUri = resolveRedirectUri(currentUri, response);
            } finally {
                response.close();
            }
        }
        throw new IOException("Too many redirects");
    }

    private RemoteContentResponse executeSocksRequest(URI uri, Map<String, String> headers,
                                                       RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        // Servlet 输出在后续线程消费数据，因此不能将完整视频聚合到内存。
        PipedInputStream inputStream = new PipedInputStream(64 * 1024);
        PipedOutputStream outputStream = new PipedOutputStream(inputStream);
        // 先取得响应头，再把上游字节持续写入管道。
        CompletableFuture<RemoteContentResponse> responseFuture = new CompletableFuture<>();
        Disposable request = null;
        try {
            request = HttpClient.create()
                    .responseTimeout(resolveResponseTimeout(responseTimeout))
                    .proxy(spec -> configureSocksProxy(spec, proxy))
                    .headers(requestHeaders -> applyHeaders(requestHeaders, headers))
                    .get()
                    .uri(uri.toString())
                    .responseConnection((upstreamResponse, connection) -> {
                        // 内容载体负责在客户端中断或输出完成后释放 Netty 连接。
                        responseFuture.complete(new RemoteContentResponse(
                                upstreamResponse.status().code(),
                                upstreamResponse.responseHeaders().get("Content-Type"),
                                inputStream,
                                copyHeaders(upstreamResponse.responseHeaders()),
                                () -> {
                                    closeQuietly(outputStream);
                                    connection.dispose();
                                }));
                        // 管道写入会随下游慢客户端阻塞，转至弹性线程避免占用 Netty I/O 线程。
                        return connection.inbound().receive()
                                .retain()
                                .publishOn(Schedulers.boundedElastic(), 1)
                                .doOnNext(buffer -> copyContent(buffer, outputStream))
                                .doFinally(signal -> closeQuietly(outputStream))
                                .then();
                    })
                    .subscribe(ignored -> {
                    }, exception -> responseFuture.completeExceptionally(exception));
            return responseFuture.get(60, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("SOCKS content request was interrupted", exception);
        } catch (ExecutionException exception) {
            throw new IOException("Failed to fetch content through SOCKS proxy", exception.getCause());
        } catch (TimeoutException exception) {
            throw new IOException("SOCKS content request timed out", exception);
        } finally {
            // 响应头到达前失败时主动取消订阅，避免遗留代理连接。
            if (!responseFuture.isDone() && request != null) {
                request.dispose();
            }
            if (responseFuture.isCompletedExceptionally() || responseFuture.isCancelled()) {
                closeQuietly(inputStream);
                closeQuietly(outputStream);
            }
        }
    }

    private RemoteContentResponse executeSocksPostRequest(URI uri, Map<String, String> headers, byte[] requestBody,
                                                           RemoteContentProxy proxy, Duration responseTimeout) throws IOException {
        PipedInputStream inputStream = new PipedInputStream(64 * 1024);
        PipedOutputStream outputStream = new PipedOutputStream(inputStream);
        CompletableFuture<RemoteContentResponse> responseFuture = new CompletableFuture<>();
        Disposable request = null;
        try {
            request = HttpClient.create()
                    .responseTimeout(resolveResponseTimeout(responseTimeout))
                    .proxy(spec -> configureSocksProxy(spec, proxy))
                    .headers(requestHeaders -> applyHeaders(requestHeaders, headers))
                    .post()
                    .uri(uri.toString())
                    .send(Mono.just(Unpooled.wrappedBuffer(requestBody == null ? new byte[0] : requestBody)))
                    .responseConnection((upstreamResponse, connection) -> {
                        responseFuture.complete(new RemoteContentResponse(
                                upstreamResponse.status().code(),
                                upstreamResponse.responseHeaders().get("Content-Type"),
                                inputStream,
                                copyHeaders(upstreamResponse.responseHeaders()),
                                () -> {
                                    closeQuietly(outputStream);
                                    connection.dispose();
                                }));
                        return connection.inbound().receive()
                                .retain()
                                .publishOn(Schedulers.boundedElastic(), 1)
                                .doOnNext(buffer -> copyContent(buffer, outputStream))
                                .doFinally(signal -> closeQuietly(outputStream))
                                .then();
                    })
                    .subscribe(ignored -> {
                    }, exception -> responseFuture.completeExceptionally(exception));
            return responseFuture.get(resolveResponseTimeout(responseTimeout).toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("SOCKS content request was interrupted", exception);
        } catch (ExecutionException exception) {
            throw new IOException("Failed to fetch content through SOCKS proxy", exception.getCause());
        } catch (TimeoutException exception) {
            throw new IOException("SOCKS content request timed out", exception);
        } finally {
            if (!responseFuture.isDone() && request != null) {
                request.dispose();
            }
            if (responseFuture.isCompletedExceptionally() || responseFuture.isCancelled()) {
                closeQuietly(inputStream);
                closeQuietly(outputStream);
            }
        }
    }

    private void copyContent(ByteBuf buffer, PipedOutputStream outputStream) {
        try {
            byte[] content = new byte[buffer.readableBytes()];
            buffer.readBytes(content);
            outputStream.write(content);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        } finally {
            ReferenceCountUtil.release(buffer);
        }
    }

    private void closeQuietly(AutoCloseable resource) {
        if (resource == null) {
            return;
        }
        try {
            resource.close();
        } catch (Exception exception) {
            // 管道关闭属于客户端主动断开，不应覆盖原始下载结果。
        }
    }

    private void configureSocksProxy(ProxyProvider.TypeSpec spec, RemoteContentProxy proxy) {
        ProxyProvider.Builder builder = spec.type(ProxyProvider.Proxy.SOCKS5)
                .host(proxy.getHost())
                .port(proxy.getPort())
                .connectTimeoutMillis(10_000L);
        if (proxy.hasCredentials()) {
            builder.username(proxy.getUsername()).password(ignored -> proxy.getPassword());
        }
    }

    private HttpGet buildGetRequest(URI uri, Map<String, String> headers) {
        return buildGetRequest(uri, headers, null);
    }

    private HttpGet buildGetRequest(URI uri, Map<String, String> headers, Duration responseTimeout) {
        HttpGet request = new HttpGet(uri);
        if (responseTimeout != null) {
            request.setConfig(RequestConfig.custom()
                    .setResponseTimeout(Timeout.ofMilliseconds(Math.max(1L, responseTimeout.toMillis())))
                    .build());
        }
        applyHeaders(request, headers);
        return request;
    }

    private HttpPost buildPostRequest(URI uri, Map<String, String> headers, byte[] requestBody,
                                      Duration responseTimeout) {
        HttpPost request = new HttpPost(uri);
        if (responseTimeout != null) {
            request.setConfig(RequestConfig.custom()
                    .setResponseTimeout(Timeout.ofMilliseconds(Math.max(1L, responseTimeout.toMillis())))
                    .build());
        }
        request.setEntity(new ByteArrayEntity(requestBody == null ? new byte[0] : requestBody, null));
        applyHeaders(request, headers);
        return request;
    }

    private HttpDelete buildDeleteRequest(URI uri, Map<String, String> headers, byte[] requestBody,
                                          Duration responseTimeout) {
        HttpDelete request = new HttpDelete(uri);
        if (responseTimeout != null) {
            request.setConfig(RequestConfig.custom()
                    .setResponseTimeout(Timeout.ofMilliseconds(Math.max(1L, responseTimeout.toMillis())))
                    .build());
        }
        request.setEntity(new ByteArrayEntity(requestBody == null ? new byte[0] : requestBody, null));
        applyHeaders(request, headers);
        return request;
    }

    private Duration resolveResponseTimeout(Duration responseTimeout) {
        return responseTimeout == null ? Duration.ofSeconds(60) : responseTimeout;
    }

    private void applyHeaders(org.apache.hc.core5.http.HttpMessage request, Map<String, String> headers) {
        if (headers == null) {
            return;
        }
        headers.forEach((name, value) -> {
            if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                request.setHeader(name, value);
            }
        });
    }

    private void applyHeaders(io.netty.handler.codec.http.HttpHeaders requestHeaders, Map<String, String> headers) {
        if (headers == null) {
            return;
        }
        headers.forEach((name, value) -> {
            if (name != null && !name.isBlank() && value != null && !value.isBlank()) {
                requestHeaders.set(name, value);
            }
        });
    }

    private URI resolveRedirectUri(URI currentUri, CloseableHttpResponse response) throws IOException {
        Header location = response.getFirstHeader("Location");
        if (location == null || location.getValue() == null || location.getValue().isBlank()) {
            throw new IOException("Redirect response has no Location header");
        }
        return ssrfUrlPolicy.validate(currentUri.resolve(location.getValue()).toString());
    }

    private URI resolveRedirectUri(URI currentUri, RemoteContentResponse response) throws IOException {
        String location = response.getHeaderValue("Location");
        if (location == null || location.isBlank()) {
            throw new IOException("Redirect response has no Location header");
        }
        return ssrfUrlPolicy.validate(currentUri.resolve(location).toString());
    }

    private Map<String, String> copyHeaders(io.netty.handler.codec.http.HttpHeaders upstreamHeaders) {
        // SOCKS 重定向仍需读取 Location，不能只保留 Content-Type。
        Map<String, String> headers = new LinkedHashMap<>();
        upstreamHeaders.forEach(header -> headers.put(header.getKey(), header.getValue()));
        return headers;
    }

    private boolean isRedirect(int statusCode) {
        return statusCode == 301 || statusCode == 302 || statusCode == 303 || statusCode == 307 || statusCode == 308;
    }

}
