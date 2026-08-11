package com.tingyao.ai.newapi.domain.relay.qwen.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ali.realtime.config.QwenRealtimeAsrChannelConfig;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEvent;
import com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventListener;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.Assumptions;

/** 使用环境变量执行最小 Qwen-ASR WebSocket 连通性验证。 */
@EnabledIfEnvironmentVariable(named = "QWEN_API_KEY", matches = ".+")
@EnabledIfEnvironmentVariable(named = "QWEN_REALTIME_ASR_WORKSPACE_ID", matches = ".+")
class QwenRealtimeAsrEnvironmentTest {

    private static final String DEFAULT_MODEL = "qwen3-asr-flash-realtime";

    @Test
    void shouldConnectAndFinishEmptyVadSession() throws Exception {
        String workspaceId = System.getenv("QWEN_REALTIME_ASR_WORKSPACE_ID");
        String apiKey = System.getenv("QWEN_API_KEY");
        String endpoint = "wss://" + workspaceId
                + ".cn-beijing.maas.aliyuncs.com/api-ws/v1/realtime?model=" + DEFAULT_MODEL;
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        QwenRealtimeAsrClient client = new QwenRealtimeAsrClient(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build(), new ObjectMapper(), new QwenRealtimeAsrResponseMapper());
        QwenRealtimeAsrSession session = client.open(new QwenRealtimeAsrChannelConfig(endpoint, apiKey,
                DEFAULT_MODEL, "zh"), new RealtimeAsrEventListener() {
                    @Override
                    public void onEvent(RealtimeAsrEvent event) {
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
            session.endInput();
            assertThat(completed.await(30, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
        } finally {
            session.close();
        }
    }

    @Test
    void shouldTranscribePcmAudioFile() throws Exception {
        String audioFile = System.getenv("QWEN_REALTIME_ASR_AUDIO_FILE");
        Assumptions.assumeTrue(audioFile != null && Files.isRegularFile(Path.of(audioFile)));
        byte[] pcmAudio = readPcm16MonoAudio(Path.of(audioFile));
        String workspaceId = System.getenv("QWEN_REALTIME_ASR_WORKSPACE_ID");
        String endpoint = "wss://" + workspaceId
                + ".cn-beijing.maas.aliyuncs.com/api-ws/v1/realtime?model=" + DEFAULT_MODEL;
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        AtomicReference<String> finalTranscript = new AtomicReference<>();
        QwenRealtimeAsrClient client = new QwenRealtimeAsrClient(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build(), new ObjectMapper(), new QwenRealtimeAsrResponseMapper());
        QwenRealtimeAsrSession session = client.open(new QwenRealtimeAsrChannelConfig(endpoint,
                System.getenv("QWEN_API_KEY"), DEFAULT_MODEL, "en"), new RealtimeAsrEventListener() {
                    @Override
                    public void onEvent(RealtimeAsrEvent event) {
                        if (event.getType() == com.tingyao.ai.newapi.domain.relay.realtime.event.RealtimeAsrEventType.TRANSCRIPT_FINAL) {
                            finalTranscript.set(event.getTranscript());
                        }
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
            Thread.sleep(500);
            for (int offset = 0; offset < pcmAudio.length; offset += 3_200) {
                session.appendAudio(Arrays.copyOfRange(pcmAudio, offset, Math.min(offset + 3_200, pcmAudio.length)));
            }
            session.endInput();
            assertThat(completed.await(60, TimeUnit.SECONDS)).isTrue();
            assertThat(failure.get()).isNull();
            assertThat(finalTranscript.get()).isNotBlank();
            System.out.println("Qwen ASR transcript: " + finalTranscript.get());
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
