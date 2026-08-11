package com.tingyao.ai.newapi.domain.security.turnstile;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

/** 使用 Go 同一 siteverify 地址校验 Turnstile token。 */
@Component
public class CloudflareTurnstileVerificationClient implements TurnstileVerificationClient {

    private static final String VERIFY_URI = "https://challenges.cloudflare.com/turnstile/v0/siteverify";

    private final WebClient webClient;

    public CloudflareTurnstileVerificationClient(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder.build();
    }

    @Override
    public boolean verify(String secretKey, String token, String clientIp) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("secret", secretKey);
        formData.add("response", token);
        formData.add("remoteip", clientIp);
        TurnstileSiteVerifyResponse response = webClient.post()
                .uri(VERIFY_URI)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(BodyInserters.fromFormData(formData))
                .retrieve()
                .bodyToMono(TurnstileSiteVerifyResponse.class)
                .block();
        return response != null && response.isSuccess();
    }
}
