package com.tingyao.ai.newapi.domain.payment.epay.protocol;

import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPurchaseRequest;
import org.springframework.stereotype.Component;

import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 对齐 go-epay v0.0.4 的表单生成和 MD5 验签。 */
@Component
public class EpayProtocolClient {

    public static final String TRADE_SUCCESS = "TRADE_SUCCESS";
    private static final String SIGN_TYPE = "MD5";
    private static final String SUBMIT_PATH = "submit.php";

    public EpayPaymentForm createPaymentForm(EpaySettings settings, EpayPurchaseRequest request) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("pid", settings.getMerchantId());
        parameters.put("type", request.getPaymentMethod());
        parameters.put("out_trade_no", request.getTradeNo());
        parameters.put("notify_url", request.getNotifyUrl());
        parameters.put("name", request.getName());
        parameters.put("money", request.getMoney().setScale(2, RoundingMode.HALF_UP).toPlainString());
        parameters.put("device", "pc");
        parameters.put("sign_type", SIGN_TYPE);
        parameters.put("return_url", request.getReturnUrl());
        parameters.put("sign", generateSignature(parameters, settings.getMerchantKey()));
        return new EpayPaymentForm(buildSubmitUrl(settings.getGatewayBaseUrl()), parameters);
    }

    public Optional<EpayCallbackPayload> verifyCallback(Map<String, String> parameters, String merchantKey) {
        if (parameters == null || parameters.isEmpty()) {
            return Optional.empty();
        }
        String providedSignature = parameters.get("sign");
        if (providedSignature == null || providedSignature.isEmpty()) {
            return Optional.empty();
        }
        String expectedSignature = generateSignature(parameters, merchantKey);
        if (!MessageDigest.isEqual(
                providedSignature.getBytes(StandardCharsets.US_ASCII),
                expectedSignature.getBytes(StandardCharsets.US_ASCII))) {
            return Optional.empty();
        }
        return Optional.of(new EpayCallbackPayload(
                value(parameters, "type"),
                value(parameters, "trade_no"),
                value(parameters, "out_trade_no"),
                value(parameters, "name"),
                value(parameters, "money"),
                value(parameters, "trade_status")
        ));
    }

    /** 签名串不做 URL 编码，严格复刻 go-epay 的 key=value&key=value 拼接。 */
    public String generateSignature(Map<String, String> parameters, String merchantKey) {
        List<Map.Entry<String, String>> entries = new ArrayList<>();
        for (Map.Entry<String, String> entry : parameters.entrySet()) {
            if ("sign".equals(entry.getKey()) || "sign_type".equals(entry.getKey())) {
                continue;
            }
            if (entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            entries.add(entry);
        }
        entries.sort(Comparator.comparing(Map.Entry::getKey));

        StringBuilder content = new StringBuilder();
        for (Map.Entry<String, String> entry : entries) {
            if (!content.isEmpty()) {
                content.append('&');
            }
            content.append(entry.getKey()).append('=').append(entry.getValue());
        }
        content.append(merchantKey == null ? "" : merchantKey);
        return md5Hex(content.toString());
    }

    private String buildSubmitUrl(URI baseUrl) {
        String path = baseUrl.getPath() == null ? "" : baseUrl.getPath();
        path = path.endsWith("/") ? path + SUBMIT_PATH : path + "/" + SUBMIT_PATH;
        try {
            return new URI(baseUrl.getScheme(), baseUrl.getAuthority(), path, null, null).toString();
        } catch (Exception exception) {
            throw new IllegalArgumentException("Epay gateway URL is invalid", exception);
        }
    }

    private String value(Map<String, String> parameters, String key) {
        String value = parameters.get(key);
        return value == null ? "" : value;
    }

    private String md5Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte item : digest) {
                hex.append(String.format("%02x", item & 0xff));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("MD5 algorithm is not available", exception);
        }
    }
}
