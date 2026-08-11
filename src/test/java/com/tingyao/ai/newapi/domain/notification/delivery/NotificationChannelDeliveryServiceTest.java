package com.tingyao.ai.newapi.domain.notification.delivery;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.notification.enums.NotificationMethod;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationMessage;
import com.tingyao.ai.newapi.domain.notification.model.UserNotificationSettings;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedNotificationClient;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class NotificationChannelDeliveryServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SsrfProtectedNotificationClient notificationClient = mock(SsrfProtectedNotificationClient.class);
    private final NotificationChannelDeliveryService service = new NotificationChannelDeliveryService(
            objectMapper,
            Clock.fixed(Instant.parse("2026-07-25T12:34:56Z"), ZoneOffset.UTC),
            new NotificationContentRenderer(),
            notificationClient
    );

    @Test
    void sendsSignedWebhookPayloadWithTemplateValues() throws Exception {
        UserNotificationMessage message = new UserNotificationMessage(
                1, "quota_exceed", "Quota", "Remaining {{value}}", List.of(50));
        UserNotificationSettings settings = settings(NotificationMethod.WEBHOOK,
                "https://notify.example.com/webhook", "secret", "", "", "", 0);

        service.sendWebhook(settings, message);

        ArgumentCaptor<Map<String, String>> headersCaptor = mapCaptor();
        ArgumentCaptor<byte[]> payloadCaptor = ArgumentCaptor.forClass(byte[].class);
        verify(notificationClient).post(eq("https://notify.example.com/webhook"), headersCaptor.capture(),
                payloadCaptor.capture());
        JsonNode payload = objectMapper.readTree(payloadCaptor.getValue());
        assertThat(payload.get("type").asText()).isEqualTo("quota_exceed");
        assertThat(payload.get("content").asText()).isEqualTo("Remaining {{value}}");
        assertThat(payload.get("values").get(0).asInt()).isEqualTo(50);
        assertThat(payload.get("timestamp").asLong()).isEqualTo(1784982896L);
        assertThat(headersCaptor.getValue().get("X-Webhook-Signature"))
                .isEqualTo(hmacSha256("secret", payloadCaptor.getValue()));
    }

    @Test
    void rendersBarkTemplateValuesBeforeQueryEncoding() throws Exception {
        UserNotificationSettings settings = settings(NotificationMethod.BARK, "", "",
                "https://bark.example.com/push?title={{title}}&body={{content}}", "", "", 0);
        UserNotificationMessage message = new UserNotificationMessage(
                2, "quota_exceed", "Quota warning", "Remaining {{value}}", List.of(10));

        service.sendBark(settings, message);

        verify(notificationClient).get(
                "https://bark.example.com/push?title=Quota+warning&body=Remaining+10",
                Map.of("User-Agent", "OneAPI-Bark-Notify/1.0"));
    }

    @Test
    void sendsGotifyJsonWithEncodedTokenAndNormalizedPriority() throws Exception {
        UserNotificationSettings settings = settings(NotificationMethod.GOTIFY, "", "", "",
                "https://gotify.example.com/", "a token", 11);
        UserNotificationMessage message = new UserNotificationMessage(
                3, "quota_exceed", "Quota", "Remaining {{value}}", List.of(8));

        service.sendGotify(settings, message);

        ArgumentCaptor<Map<String, String>> headersCaptor = mapCaptor();
        ArgumentCaptor<byte[]> payloadCaptor = ArgumentCaptor.forClass(byte[].class);
        verify(notificationClient).post(eq("https://gotify.example.com/message?token=a+token"), headersCaptor.capture(),
                payloadCaptor.capture());
        JsonNode payload = objectMapper.readTree(payloadCaptor.getValue());
        assertThat(payload.get("message").asText()).isEqualTo("Remaining 8");
        assertThat(payload.get("priority").asInt()).isEqualTo(5);
        assertThat(headersCaptor.getValue()).containsEntry("User-Agent", "NewAPI-Gotify-Notify/1.0");
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<Map<String, String>> mapCaptor() {
        return (ArgumentCaptor<Map<String, String>>) (ArgumentCaptor<?>) ArgumentCaptor.forClass(Map.class);
    }

    private UserNotificationSettings settings(NotificationMethod method,
                                              String webhookUrl,
                                              String webhookSecret,
                                              String barkUrl,
                                              String gotifyUrl,
                                              String gotifyToken,
                                              int gotifyPriority) {
        return new UserNotificationSettings(method, 100, "", webhookUrl, webhookSecret, barkUrl,
                gotifyUrl, gotifyToken, gotifyPriority, false);
    }

    private String hmacSha256(String secret, byte[] payload) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return java.util.HexFormat.of().formatHex(mac.doFinal(payload));
    }
}
