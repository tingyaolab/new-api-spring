package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.tts.config.QwenRealtimeTtsChannelConfig;
import com.tingyao.ai.newapi.domain.relay.realtime.session.RealtimeTtsAudioListener;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** 使用环境变量执行最小 Qwen-TTS-Realtime 真实调用验证。 */
@EnabledIfEnvironmentVariable(named = "QWEN_API_KEY", matches = ".+")
class QwenRealtimeTtsEnvironmentTest {

    private static final String MODEL = "qwen3-tts-flash-realtime";
    private static final String ENDPOINT = "wss://dashscope.aliyuncs.com/api-ws/v1/realtime?model=" + MODEL;

    @Test
    void shouldSynthesizePcmAudio() throws Exception {
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicInteger audioByteCount = new AtomicInteger();
        QwenRealtimeTtsClient client = new QwenRealtimeTtsClient(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build(), new ObjectMapper(), new QwenRealtimeTtsResponseMapper(new ObjectMapper()));
        QwenRealtimeTtsSession session = client.open(new QwenRealtimeTtsChannelConfig(ENDPOINT,
                System.getenv("QWEN_API_KEY"), null, "Cherry"), new RealtimeTtsAudioListener() {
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
            session.start();
            session.appendText("This is a Qwen realtime text to speech verification.");
            session.endInput();

            assertThat(completed.await(90, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
            assertThat(audioByteCount.get()).isPositive();
            System.out.println("Qwen TTS audio bytes: " + audioByteCount.get());
        } finally {
            session.close();
        }
    }
}
