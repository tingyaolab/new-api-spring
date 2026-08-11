package com.tingyao.ai.newapi.domain.channel.google.realtime.config;

/** Google 实时转写渠道的非敏感设置。 */
public class GoogleStreamingAsrSettings {

    private final String location;
    private final String endpoint;
    private final String recognizer;
    private final String model;
    private final String languageCode;
    private final int deadlineSeconds;
    private final boolean voiceActivityEventsEnabled;
    private final Long speechBeginTimeoutMillis;
    private final Long speechEndTimeoutMillis;

    public GoogleStreamingAsrSettings(String location, String endpoint, String recognizer, String model,
                                      String languageCode, int deadlineSeconds, boolean voiceActivityEventsEnabled,
                                      Long speechBeginTimeoutMillis, Long speechEndTimeoutMillis) {
        this.location = location;
        this.endpoint = endpoint;
        this.recognizer = recognizer;
        this.model = model;
        this.languageCode = languageCode;
        this.deadlineSeconds = deadlineSeconds;
        this.voiceActivityEventsEnabled = voiceActivityEventsEnabled;
        this.speechBeginTimeoutMillis = speechBeginTimeoutMillis;
        this.speechEndTimeoutMillis = speechEndTimeoutMillis;
    }

    public String getLocation() {
        return location;
    }

    public String getEndpoint() {
        return endpoint;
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

    public int getDeadlineSeconds() {
        return deadlineSeconds;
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
