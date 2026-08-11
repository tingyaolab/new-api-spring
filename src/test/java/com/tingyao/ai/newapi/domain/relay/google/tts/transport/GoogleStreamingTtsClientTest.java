package com.tingyao.ai.newapi.domain.relay.google.tts.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.cloud.texttospeech.v1.AudioEncoding;
import com.google.cloud.texttospeech.v1.StreamingSynthesizeRequest;
import com.google.cloud.texttospeech.v1.StreamingSynthesizeResponse;
import com.google.protobuf.ByteString;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;
import io.grpc.Server;
import io.grpc.ServerServiceDefinition;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.ServerCalls;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GoogleStreamingTtsClientTest {

    private Server server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.shutdownNow();
        }
    }

    @Test
    void sendsConfigAndTextThenReceivesAudioChunks() throws Exception {
        AtomicInteger receivedRequestCount = new AtomicInteger();
        AtomicReference<StreamingSynthesizeRequest> configRequest = new AtomicReference<>();
        String serverName = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(service(receivedRequestCount, configRequest))
                .build()
                .start();
        GoogleStreamingTtsClient client = new GoogleStreamingTtsClient(callConfig ->
                InProcessChannelBuilder.forName(callConfig.getEndpoint()).directExecutor().build());
        CountDownLatch completed = new CountDownLatch(1);
        AtomicReference<byte[]> audioChunk = new AtomicReference<>();
        GoogleStreamingTtsSession session = client.openSession(
                new GoogleGrpcCallConfig(serverName, "test-token", 10, false),
                new TestListener(completed, audioChunk)
        );

        session.start(new GoogleStreamingTtsStartRequest(
                "en-US", "en-US-Chirp3-HD-Charon", "chirp3-hd", 24_000, 1.0));
        session.appendText("Hello streaming TTS.");
        session.endInput();

        assertThat(completed.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(receivedRequestCount.get()).isEqualTo(2);
        assertThat(configRequest.get().getStreamingConfig().getVoice().getName())
                .isEqualTo("en-US-Chirp3-HD-Charon");
        assertThat(configRequest.get().getStreamingConfig().getStreamingAudioConfig().getAudioEncoding())
                .isEqualTo(AudioEncoding.PCM);
        assertThat(configRequest.get().getStreamingConfig().getStreamingAudioConfig().getSampleRateHertz())
                .isEqualTo(24_000);
        assertThat(audioChunk.get()).containsExactly((byte) 1, (byte) 2, (byte) 3);
    }

    private ServerServiceDefinition service(AtomicInteger receivedRequestCount,
                                            AtomicReference<StreamingSynthesizeRequest> configRequest) {
        return ServerServiceDefinition.builder("google.cloud.texttospeech.v1.TextToSpeech")
                .addMethod(GoogleStreamingTtsClient.STREAMING_SYNTHESIZE_METHOD,
                        ServerCalls.asyncBidiStreamingCall(responseObserver -> new StreamObserver<>() {
                            @Override
                            public void onNext(StreamingSynthesizeRequest request) {
                                receivedRequestCount.incrementAndGet();
                                if (request.hasStreamingConfig()) {
                                    configRequest.set(request);
                                }
                                if (request.hasInput()) {
                                    responseObserver.onNext(StreamingSynthesizeResponse.newBuilder()
                                            .setAudioContent(ByteString.copyFrom(new byte[] {1, 2, 3}))
                                            .build());
                                }
                            }

                            @Override
                            public void onError(Throwable throwable) {
                            }

                            @Override
                            public void onCompleted() {
                                responseObserver.onCompleted();
                            }
                        }))
                .build();
    }

    private static class TestListener implements GoogleStreamingTtsListener {

        private final CountDownLatch completed;
        private final AtomicReference<byte[]> audioChunk;

        private TestListener(CountDownLatch completed, AtomicReference<byte[]> audioChunk) {
            this.completed = completed;
            this.audioChunk = audioChunk;
        }

        @Override
        public void onAudioChunk(byte[] audioBytes) {
            audioChunk.set(audioBytes);
        }

        @Override
        public void onError(Throwable throwable) {
            completed.countDown();
        }

        @Override
        public void onCompleted() {
            completed.countDown();
        }
    }
}
