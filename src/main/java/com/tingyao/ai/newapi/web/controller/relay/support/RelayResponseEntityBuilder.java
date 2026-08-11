package com.tingyao.ai.newapi.web.controller.relay.support;

import com.tingyao.ai.newapi.domain.relay.common.RelayHttpResponse;
import com.tingyao.ai.newapi.domain.relay.common.RelayStreamHttpResponse;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 将 Relay 编排结果转换为 HTTP 响应，供各协议入口复用。 */
public final class RelayResponseEntityBuilder {

    private RelayResponseEntityBuilder() {
    }

    public static ResponseEntity<StreamingResponseBody> from(RelayHttpResponse relayHttpResponse) {
        // 非流式内容统一经 StreamingResponseBody 写出，保持与流式入口一致的响应边界。
        HttpHeaders responseHeaders = copyRelayResponseHeaders(relayHttpResponse.getHeaders());
        return ResponseEntity.status(relayHttpResponse.getStatusCode())
                .headers(responseHeaders)
                .body(outputStream -> {
                    if (relayHttpResponse.getBodyBytes() != null) {
                        outputStream.write(relayHttpResponse.getBodyBytes());
                    } else {
                        outputStream.write(relayHttpResponse.getBody().getBytes(StandardCharsets.UTF_8));
                    }
                    outputStream.flush();
                });
    }

    public static ResponseEntity<StreamingResponseBody> from(RelayStreamHttpResponse relayStreamHttpResponse) {
        // SSE 等流式响应由 RelayStreamService 提供写出函数。
        HttpHeaders responseHeaders = copyRelayResponseHeaders(relayStreamHttpResponse.getHeaders());
        return ResponseEntity.status(relayStreamHttpResponse.getStatusCode())
                .headers(responseHeaders)
                .body(relayStreamHttpResponse.getStreamingResponseBody());
    }

    private static HttpHeaders copyRelayResponseHeaders(HttpHeaders relayHeaders) {
        // 只复制已由 Relay 过滤后的上游头，避免绕过现有头部白名单。
        HttpHeaders responseHeaders = new HttpHeaders();
        relayHeaders.forEach((headerName, headerValues) -> headerValues.forEach(
                headerValue -> responseHeaders.add(headerName, headerValue)
        ));
        return responseHeaders;
    }
}
