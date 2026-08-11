package com.tingyao.ai.newapi.domain.relay.google.model;

/** Google Streaming STT 首包配置。 */
public class GoogleStreamingAsrStartRequest {

    private final String recognizer;
    private final String model;
    private final String languageCode;
    private final int sampleRateHertz;
    private final boolean interimResults;
    private final boolean voiceActivityEventsEnabled;
    private final Long speechBeginTimeoutMillis;
    private final Long speechEndTimeoutMillis;

    public GoogleStreamingAsrStartRequest(String recognizer, String model, String languageCode,
                                          int sampleRateHertz, boolean interimResults) {
        this(recognizer, model, languageCode, sampleRateHertz, interimResults, false, null, null);
    }

    public GoogleStreamingAsrStartRequest(String recognizer, String model, String languageCode,
                                          int sampleRateHertz, boolean interimResults,
                                          boolean voiceActivityEventsEnabled, Long speechBeginTimeoutMillis,
                                          Long speechEndTimeoutMillis) {
        this.recognizer = recognizer;
        this.model = model;
        this.languageCode = languageCode;
        this.sampleRateHertz = sampleRateHertz;
        this.interimResults = interimResults;
        this.voiceActivityEventsEnabled = voiceActivityEventsEnabled;
        this.speechBeginTimeoutMillis = speechBeginTimeoutMillis;
        this.speechEndTimeoutMillis = speechEndTimeoutMillis;
    }

    public String getRecognizer() {
        return recognizer;
    }

    public String getModel() {
        return model;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public int getSampleRateHertz() {
        return sampleRateHertz;
    }

    public boolean isInterimResults() {
        return interimResults;
    }

    public boolean isVoiceActivityEventsEnabled() {
        return voiceActivityEventsEnabled;
    }

    public Long getSpeechBeginTimeoutMillis() {
        return speechBeginTimeoutMillis;
    }

    public Long getSpeechEndTimeoutMillis() {
        return speechEndTimeoutMillis;
    }
}
