package com.tingyao.ai.newapi.domain.relay.google.tts.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiAccessTokenService;
import com.tingyao.ai.newapi.domain.channel.vertex.VertexAiServiceAccountToken;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.transport.DefaultGoogleManagedChannelFactory;
import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.reactive.function.client.WebClient;

/** 使用环境变量执行最小 Google Streaming TTS 真实调用验证。 */
@EnabledIfEnvironmentVariable(named = "GOOGLE_STREAMING_TTS_SERVICE_ACCOUNT_FILE", matches = ".+")
class GoogleStreamingTtsEnvironmentTest {

    @Test
    void shouldSynthesizePcmAudio() throws Exception {
        String credentialsJson = Files.readString(Path.of(System.getenv("GOOGLE_STREAMING_TTS_SERVICE_ACCOUNT_FILE")));
        VertexAiAccessTokenService tokenService = new VertexAiAccessTokenService(new ObjectMapper(), WebClient.builder());
        VertexAiServiceAccountToken serviceAccountToken = tokenService.getAccessToken(9_999_998, credentialsJson);
        GoogleStreamingTtsClient client = new GoogleStreamingTtsClient(new DefaultGoogleManagedChannelFactory());
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger audioByteCount = new AtomicInteger();
        GoogleStreamingTtsSession session = client.openSession(new GoogleGrpcCallConfig("texttospeech.googleapis.com:443",
                serviceAccountToken.getAccessToken(), 120, true), new GoogleStreamingTtsListener() {
                    @Override
                    public void onAudioChunk(byte[] audioBytes) {
                        audioByteCount.addAndGet(audioBytes.length);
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
            session.start(new GoogleStreamingTtsStartRequest(
                    "en-US", "en-US-Chirp3-HD-Charon", null, 24_000, 1.0));
            session.appendText("This is a Google streaming text to speech verification.");
            session.endInput();

            assertThat(completed.await(90, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
            assertThat(audioByteCount.get()).isPositive();
            System.out.println("Google TTS audio bytes: " + audioByteCount.get());
        } finally {
            session.close();
        }
    }
}
