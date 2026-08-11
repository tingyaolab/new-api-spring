package com.tingyao.ai.newapi.domain.payment.epay.protocol;

import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPurchaseRequest;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class EpayProtocolClientTest {

    private final EpayProtocolClient protocolClient = new EpayProtocolClient();

    @Test
    void generatesGoEpayCompatibleFixedSignatureVector() {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("pid", "1001");
        parameters.put("type", "alipay");
        parameters.put("out_trade_no", "USR7NOabc123");
        parameters.put("notify_url", "https://api.example.com/api/user/epay/notify");
        parameters.put("name", "TUC10");
        parameters.put("money", "12.34");
        parameters.put("device", "pc");
        parameters.put("sign_type", "MD5");
        parameters.put("return_url", "https://app.example.com/console/log");

        String signature = protocolClient.generateSignature(parameters, "secret");

        assertThat(signature).isEqualTo("58e04236145a7e3844eee96fe6c794dd");
    }

    @Test
    void createsSubmitFormAndVerifiesSignedCallback() {
        EpaySettings settings = new EpaySettings(
                URI.create("https://pay.example.com/gateway"),
                "1001",
                "secret",
                "https://app.example.com",
                "https://api.example.com",
                "classic",
                BigDecimal.ONE,
                1L,
                Map.of("default", BigDecimal.ONE),
                Map.of(),
                List.of(),
                List.of()
        );
        EpayPaymentForm form = protocolClient.createPaymentForm(settings, new EpayPurchaseRequest(
                "alipay", "USR7NOabc123", "TUC10", new BigDecimal("12.34"),
                "https://api.example.com/api/user/epay/notify",
                "https://app.example.com/console/log"));

        assertThat(form.getUrl()).isEqualTo("https://pay.example.com/gateway/submit.php");
        assertThat(form.getParameters()).containsEntry("sign_type", "MD5");

        Map<String, String> callback = new LinkedHashMap<>();
        callback.put("pid", "1001");
        callback.put("type", "alipay");
        callback.put("trade_no", "gateway-1");
        callback.put("out_trade_no", "USR7NOabc123");
        callback.put("money", "12.34");
        callback.put("trade_status", EpayProtocolClient.TRADE_SUCCESS);
        callback.put("sign_type", "MD5");
        callback.put("sign", protocolClient.generateSignature(callback, "secret"));

        EpayCallbackPayload payload = protocolClient.verifyCallback(callback, "secret").orElseThrow();
        assertThat(payload.getServiceTradeNo()).isEqualTo("USR7NOabc123");
        assertThat(payload.getType()).isEqualTo("alipay");

        callback.put("money", "99.99");
        assertThat(protocolClient.verifyCallback(callback, "secret")).isEmpty();
    }
}
