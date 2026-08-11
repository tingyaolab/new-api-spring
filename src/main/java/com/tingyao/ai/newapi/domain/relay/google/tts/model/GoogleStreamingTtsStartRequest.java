package com.tingyao.ai.newapi.domain.relay.google.tts.model;

/** Google Streaming TTS 首包配置。 */
public class GoogleStreamingTtsStartRequest {

    private final String languageCode;
    private final String voiceName;
    private final String modelName;
    private final int sampleRateHertz;
    private final double speakingRate;

    public GoogleStreamingTtsStartRequest(String languageCode, String voiceName, String modelName,
                                          int sampleRateHertz, double speakingRate) {
        this.languageCode = languageCode;
        this.voiceName = voiceName;
        this.modelName = modelName;
        this.sampleRateHertz = sampleRateHertz;
        this.speakingRate = speakingRate;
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

    public int getSampleRateHertz() {
        return sampleRateHertz;
    }

    public double getSpeakingRate() {
        return speakingRate;
    }
}
