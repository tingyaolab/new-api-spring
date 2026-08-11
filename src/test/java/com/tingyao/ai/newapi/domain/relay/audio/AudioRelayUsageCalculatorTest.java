package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayMode;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockMultipartHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class AudioRelayUsageCalculatorTest {

    @TempDir
    Path temporaryDirectory;

    private RelayOutputTokenEstimator relayOutputTokenEstimator;
    private AudioRelayUsageCalculator usageCalculator;

    @BeforeEach
    void setUp() {
        relayOutputTokenEstimator = new RelayOutputTokenEstimator();
        usageCalculator = new AudioRelayUsageCalculator(
                new AudioDurationResolver(temporaryDirectory), relayOutputTokenEstimator);
    }

    @Test
    void estimateSpeechRequestUsesUnicodeCodePointsForNonGptModel() {
        AudioRelayUsageSnapshot snapshot = usageCalculator.estimateSpeechRequest(
                request("tts-1", "mp3", "A😀中"));

        assertThat(snapshot.getInputTextTokens()).isEqualTo(3);
        assertThat(snapshot.getTotalTokens()).isEqualTo(3);
    }

    @Test
    void estimateSpeechRequestReusesModelEstimatorForGptModel() {
        String input = "A sample GPT TTS input";

        AudioRelayUsageSnapshot snapshot = usageCalculator.estimateSpeechRequest(
                request("gpt-4o-mini-tts", "mp3", input));

        assertThat(snapshot.getInputTextTokens())
                .isEqualTo(relayOutputTokenEstimator.estimateByModel("gpt-4o-mini-tts", input));
    }

    @Test
    void resolveSpeechUsageUsesPcmDurationAndGoRoundingRule() {
        AudioRelayUsageSnapshot snapshot = usageCalculator.resolveSpeechUsage(
                request("tts-1", "pcm", "hello"), new byte[48_000]);

        assertThat(snapshot.getInputTextTokens()).isEqualTo(5);
        assertThat(snapshot.getOutputAudioTokens()).isEqualTo(17);
        assertThat(snapshot.getTotalTokens()).isEqualTo(22);
    }

    @Test
    void resolveSpeechUsageReadsNonPcmMetadataBeforeUsingBodySizeFallback() {
        AudioRelayUsageSnapshot snapshot = usageCalculator.resolveSpeechUsage(
                request("tts-1", "wav", "hello"), wavBytes(1.25D));

        assertThat(snapshot.getOutputAudioTokens()).isEqualTo(33);
    }

    @Test
    void resolveSpeechUsageFallsBackToBodySizeWhenMetadataCannotBeRead() {
        AudioRelayUsageSnapshot snapshot = usageCalculator.resolveSpeechUsage(
                request("tts-1", "mp3", "hello"), new byte[1_001]);

        assertThat(snapshot.getOutputAudioTokens()).isEqualTo(2);
    }

    @Test
    void estimateMultipartRequestUsesUploadedAudioDuration() {
        MockMultipartHttpServletRequest multipartRequest = new MockMultipartHttpServletRequest();
        multipartRequest.addFile(new MockMultipartFile("file", "sample.wav", "audio/wav", wavBytes(1.25D)));

        AudioRelayUsageSnapshot snapshot = usageCalculator.estimateMultipartRequest(multipartRequest);

        assertThat(snapshot.getInputAudioTokens()).isEqualTo(33);
        assertThat(snapshot.getTotalTokens()).isEqualTo(33);
    }

    @Test
    void resolveMultipartUsageKeepsRequestEstimateWhenUpstreamUsageIsMissing() {
        AudioRelayUsageSnapshot requestEstimate = new AudioRelayUsageSnapshot(0, 0, 33, 0, 33);

        AudioRelayUsageSnapshot snapshot = usageCalculator.resolveMultipartUsage(null, requestEstimate);

        assertThat(snapshot).isSameAs(requestEstimate);
    }

    @Test
    void resolveMultipartUsagePrioritizesValidUpstreamUsage() {
        AudioRelayUsageSnapshot requestEstimate = new AudioRelayUsageSnapshot(0, 0, 33, 0, 33);
        AudioRelayUsageSnapshot upstreamUsage = new AudioRelayUsageSnapshot(20, 5, 0, 0, 25);

        AudioRelayUsageSnapshot snapshot = usageCalculator.resolveMultipartUsage(upstreamUsage, requestEstimate);

        assertThat(snapshot).isSameAs(upstreamUsage);
    }

    private ValidatedAudioRelayRequest request(String model, String responseFormat, String input) {
        return new ValidatedAudioRelayRequest(AudioRelayMode.SPEECH, model, responseFormat, input, "{}");
    }

    private byte[] wavBytes(double durationSeconds) {
        int sampleRate = 8_000;
        int bytesPerSample = 2;
        int dataLength = (int) (sampleRate * bytesPerSample * durationSeconds);
        ByteBuffer buffer = ByteBuffer.allocate(44 + dataLength).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(36 + dataLength);
        buffer.put("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(16);
        buffer.putShort((short) 1);
        buffer.putShort((short) 1);
        buffer.putInt(sampleRate);
        buffer.putInt(sampleRate * bytesPerSample);
        buffer.putShort((short) bytesPerSample);
        buffer.putShort((short) 16);
        buffer.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(dataLength);
        return buffer.array();
    }
}
