package com.tingyao.ai.newapi.domain.relay.google.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.reactive.function.client.WebClient;

/** 使用环境变量执行最小 Google Streaming STT 真实音频验证。 */
@EnabledIfEnvironmentVariable(named = "GOOGLE_STREAMING_ASR_SERVICE_ACCOUNT_FILE", matches = ".+")
@EnabledIfEnvironmentVariable(named = "GOOGLE_STREAMING_ASR_AUDIO_FILE", matches = ".+")
class GoogleStreamingAsrEnvironmentTest {

    @Test
    void shouldTranscribePcmAudioWithVoiceActivityEvents() throws Exception {
        String credentialsJson = Files.readString(Path.of(System.getenv("GOOGLE_STREAMING_ASR_SERVICE_ACCOUNT_FILE")));
        byte[] pcmAudio = readPcm16MonoAudio(Path.of(System.getenv("GOOGLE_STREAMING_ASR_AUDIO_FILE")));
        VertexAiAccessTokenService tokenService = new VertexAiAccessTokenService(new ObjectMapper(), WebClient.builder());
        VertexAiServiceAccountToken serviceAccountToken = tokenService.getAccessToken(9_999_999, credentialsJson);
        String projectId = serviceAccountToken.getCredentials().getProjectId();
        GoogleStreamingAsrClient client = new GoogleStreamingAsrClient(new DefaultGoogleManagedChannelFactory());
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<String> transcript = new AtomicReference<>();
        GoogleStreamingAsrSession session = client.openSession(new GoogleGrpcCallConfig("speech.googleapis.com:443",
                serviceAccountToken.getAccessToken(), 120, true), new GoogleStreamingAsrListener() {
                    @Override
                    public void onResponse(StreamingRecognizeResponse response) {
                        response.getResultsList().forEach(result -> {
                            if (result.getIsFinal() && result.getAlternativesCount() > 0) {
                                transcript.set(result.getAlternatives(0).getTranscript());
                            }
                        });
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        failure.compareAndSet(null, throwable);
                        completed.countDown();
                    }

                    @Override
                    public void onCompleted() {
                        completed.countDown();
                    }
                });
        try {
            session.start(new GoogleStreamingAsrStartRequest("projects/" + projectId
                    + "/locations/global/recognizers/_", "latest_long", "en-US", 16_000, true,
                    true, null, null));
            for (int offset = 0; offset < pcmAudio.length; offset += 3_200) {
                session.appendAudio(Arrays.copyOfRange(pcmAudio, offset, Math.min(offset + 3_200, pcmAudio.length)));
            }
            session.endInput();
            assertThat(completed.await(90, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
            assertThat(transcript.get()).isNotBlank();
            System.out.println("Google ASR transcript: " + transcript.get());
        } finally {
            session.close();
        }
    }

    private byte[] readPcm16MonoAudio(Path audioPath) throws Exception {
        byte[] wavBytes = Files.readAllBytes(audioPath);
        Assumptions.assumeTrue(wavBytes.length >= 44 && "RIFF".equals(new String(wavBytes, 0, 4))
                && "WAVE".equals(new String(wavBytes, 8, 4)));
        int offset = 12;
        while (offset + 8 <= wavBytes.length) {
            String chunkId = new String(wavBytes, offset, 4);
            int chunkSize = littleEndianInt(wavBytes, offset + 4);
            int chunkDataOffset = offset + 8;
            if (chunkSize < 0 || chunkDataOffset + chunkSize > wavBytes.length) break;
            if ("fmt ".equals(chunkId)) {
                Assumptions.assumeTrue(littleEndianShort(wavBytes, chunkDataOffset) == 1
                        && littleEndianShort(wavBytes, chunkDataOffset + 2) == 1
                        && littleEndianInt(wavBytes, chunkDataOffset + 4) == 16_000
                        && littleEndianShort(wavBytes, chunkDataOffset + 14) == 16);
            }
            if ("data".equals(chunkId)) return Arrays.copyOfRange(wavBytes, chunkDataOffset, chunkDataOffset + chunkSize);
            offset = chunkDataOffset + chunkSize + (chunkSize % 2);
        }
        throw new IllegalArgumentException("WAV data chunk is required");
    }

    private int littleEndianShort(byte[] bytes, int offset) {
        return (bytes[offset] & 0xff) | ((bytes[offset + 1] & 0xff) << 8);
    }

    private int littleEndianInt(byte[] bytes, int offset) {
        return littleEndianShort(bytes, offset) | (littleEndianShort(bytes, offset + 2) << 16);
    }
}
