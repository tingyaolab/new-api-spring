package com.tingyao.ai.newapi.domain.notification.delivery;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedNotificationClient;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

/** 按第三方通知协议构建负载并调用受 SSRF 保护的出站客户端。 */
@Service
public class NotificationChannelDeliveryService {

    private static final String WEBHOOK_SIGNATURE_HEADER = "X-Webhook-Signature";
    private static final String HMAC_SHA256 = "HmacSHA256";
    private static final String BARK_USER_AGENT = "OneAPI-Bark-Notify/1.0";
    private static final String GOTIFY_USER_AGENT = "NewAPI-Gotify-Notify/1.0";

    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final NotificationContentRenderer notificationContentRenderer;
    private final SsrfProtectedNotificationClient notificationClient;

    public NotificationChannelDeliveryService(ObjectMapper objectMapper,
                                              Clock clock,
                                              NotificationContentRenderer notificationContentRenderer,
                                              SsrfProtectedNotificationClient notificationClient) {
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.notificationContentRenderer = notificationContentRenderer;
        this.notificationClient = notificationClient;
    }

    /** Webhook 使用原始模板正文并携带 values，供接收方按自身策略渲染。 */
    public void sendWebhook(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        byte[] payload = writeWebhookPayload(message);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        if (settings.getWebhookSecret() != null && !settings.getWebhookSecret().isBlank()) {
            headers.put(WEBHOOK_SIGNATURE_HEADER, sign(settings.getWebhookSecret(), payload));
        }
        notificationClient.post(settings.getWebhookUrl(), headers, payload);
    }

    /** Bark URL 中的 title 与 content 模板变量必须使用查询参数编码。 */
    public void sendBark(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        String finalUrl = settings.getBarkUrl()
                .replace("{{title}}", urlEncode(message.getTitle()))
                .replace("{{content}}", urlEncode(notificationContentRenderer.render(message)));
        notificationClient.get(finalUrl, Map.of("User-Agent", BARK_USER_AGENT));
    }

    /** Gotify 使用 token 查询参数及其定义的 JSON 消息负载。 */
    public void sendGotify(UserNotificationSettings settings, UserNotificationMessage message) throws IOException {
        String finalUrl = trimTrailingSlash(settings.getGotifyUrl())
                + "/message?token=" + urlEncode(settings.getGotifyToken());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", message.getTitle());
        payload.put("message", notificationContentRenderer.render(message));
        payload.put("priority", normalizeGotifyPriority(settings.getGotifyPriority()));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json; charset=utf-8");
        headers.put("User-Agent", GOTIFY_USER_AGENT);
        notificationClient.post(finalUrl, headers, writePayload(payload));
    }

    private byte[] writeWebhookPayload(UserNotificationMessage message) {
        // LinkedHashMap 保持签名负载字段顺序稳定，便于外部接收方复算签名。
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", message.getNotificationType());
        payload.put("title", message.getTitle());
        payload.put("content", message.getContent());
        List<Object> values = message.getValues();
        // 对齐 Go 的 omitempty：空 values 不输出该字段。
        if (!values.isEmpty()) {
            payload.put("values", values);
        }
        payload.put("timestamp", clock.instant().getEpochSecond());
        return writePayload(payload);
    }

    private byte[] writePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsBytes(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize notification payload", exception);
        }
    }

    private String sign(String secret, byte[] payload) {
        try {
            // 签名必须针对序列化后的原始字节，而不是再次序列化的对象。
            Mac mac = Mac.getInstance(HMAC_SHA256);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256));
            return java.util.HexFormat.of().formatHex(mac.doFinal(payload));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Failed to sign webhook payload", exception);
        }
    }

    private String urlEncode(String value) {
        // Go 的 url.QueryEscape 与标准表单编码一样使用加号表示空格。
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private String trimTrailingSlash(String value) {
        return value != null && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private int normalizeGotifyPriority(int priority) {
        return priority < 0 || priority > 10 ? 5 : priority;
    }
}
