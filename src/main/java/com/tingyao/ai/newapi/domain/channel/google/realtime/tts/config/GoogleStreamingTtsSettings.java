package com.tingyao.ai.newapi.domain.channel.google.realtime.tts.config;

/** Google 实时语音合成渠道的非敏感设置。 */
public class GoogleStreamingTtsSettings {

    private final String endpoint;
    private final String languageCode;
    private final String voiceName;
    private final String modelName;
    private final int deadlineSeconds;
    private final double speakingRate;

    public GoogleStreamingTtsSettings(String endpoint, String languageCode, String voiceName, String modelName,
                                      int deadlineSeconds, double speakingRate) {
        this.endpoint = endpoint;
        this.languageCode = languageCode;
        this.voiceName = voiceName;
        this.modelName = modelName;
        this.deadlineSeconds = deadlineSeconds;
        this.speakingRate = speakingRate;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getLanguageCode() {
        return languageCode;
    }

    public String getVoiceName() {
        return voiceName;
    }

    public String getModelName() {
        return modelName;
    }

    public int getDeadlineSeconds() {
        return deadlineSeconds;
    }

    public double getSpeakingRate() {
        return speakingRate;
    }
}
