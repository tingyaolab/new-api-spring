package com.tingyao.ai.newapi.domain.relay.audio.model;

import java.util.LinkedHashMap;
import java.util.Map;

public class ValidatedAudioRelayRequest {

    private final AudioRelayMode relayMode;
    private final String model;
    private final String responseFormat;
    private final String input;
    private final String jsonBody;
    private final byte[] rawRequestBody;
    private final Map<String, String> requestHeaders;

    public ValidatedAudioRelayRequest(AudioRelayMode relayMode, String model, String responseFormat) {
        this(relayMode, model, responseFormat, null, null);
    }

    public ValidatedAudioRelayRequest(AudioRelayMode relayMode,
                                      String model,
                                      String responseFormat,
                                      String input,
                                      String jsonBody) {
        this(relayMode, model, responseFormat, input, jsonBody, new byte[0], Map.of());
    }

    private ValidatedAudioRelayRequest(AudioRelayMode relayMode,
                                       String model,
                                       String responseFormat,
                                       String input,
                                       String jsonBody,
                                       byte[] rawRequestBody,
                                       Map<String, String> requestHeaders) {
        this.relayMode = relayMode;
        this.model = model;
        this.responseFormat = responseFormat;
        this.input = input;
        this.jsonBody = jsonBody;
        this.rawRequestBody = rawRequestBody == null ? new byte[0] : rawRequestBody.clone();
        this.requestHeaders = requestHeaders == null ? Map.of() : Map.copyOf(new LinkedHashMap<>(requestHeaders));
    }

    public AudioRelayMode getRelayMode() {
        return relayMode;
    }

    public String getModel() {
        return model;
    }

    public String getResponseFormat() {
        return responseFormat;
    }

    public String getInput() {
        return input;
    }

    public String getJsonBody() {
        return jsonBody;
    }

    public byte[] getRawRequestBody() {
        return rawRequestBody.clone();
    }

    public Map<String, String> getRequestHeaders() {
        return requestHeaders;
    }

    /** 冻结客户端原始请求，供阶梯表达式在预扣与结算阶段复用。 */
    public ValidatedAudioRelayRequest withRequestContext(byte[] requestBody, Map<String, String> headers) {
        return new ValidatedAudioRelayRequest(
                relayMode, model, responseFormat, input, jsonBody, requestBody, headers);
    }

    /** 复用已规范化 JSON，不再保存一份原始请求体。 */
    public ValidatedAudioRelayRequest withRequestHeaders(Map<String, String> headers) {
        return new ValidatedAudioRelayRequest(
                relayMode, model, responseFormat, input, jsonBody, new byte[0], headers);
    }
}
