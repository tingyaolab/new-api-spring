package com.tingyao.ai.newapi.domain.relay.realtime.openai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** OpenAI Realtime 代理的连接与缓冲边界配置。 */
@Component
@ConfigurationProperties(prefix = "newapi.realtime-relay")
public class RealtimeRelayProperties {

    /** 上游握手超时秒数，默认 30。 */
    private int connectTimeoutSeconds = 30;

    /** 单条上游消息最大字节数，默认 4 MiB。 */
    private int maxMessageBytes = 4 * 1024 * 1024;

    /** 下游单次发送超时毫秒数，默认 10 秒。 */
    private int clientSendTimeoutMillis = 10_000;

    /** 下游待发送消息缓冲上限，默认 4 MiB。 */
    private int clientSendBufferBytes = 4 * 1024 * 1024;

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    public int getMaxMessageBytes() {
        return maxMessageBytes;
    }

    public void setMaxMessageBytes(int maxMessageBytes) {
        this.maxMessageBytes = maxMessageBytes;
    }

    public int getClientSendTimeoutMillis() {
        return clientSendTimeoutMillis;
    }

    public void setClientSendTimeoutMillis(int clientSendTimeoutMillis) {
        this.clientSendTimeoutMillis = clientSendTimeoutMillis;
    }

    public int getClientSendBufferBytes() {
        return clientSendBufferBytes;
    }

    public void setClientSendBufferBytes(int clientSendBufferBytes) {
        this.clientSendBufferBytes = clientSendBufferBytes;
    }

}
