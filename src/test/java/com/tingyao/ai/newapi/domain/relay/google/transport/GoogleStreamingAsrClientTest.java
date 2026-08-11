package com.tingyao.ai.newapi.domain.relay.google.transport;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.cloud.speech.v2.StreamingRecognizeRequest;
import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;
import io.grpc.Server;
import io.grpc.ServerServiceDefinition;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.ServerCalls;
import io.grpc.stub.StreamObserver;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class GoogleStreamingAsrClientTest {

    private Server server;

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.shutdownNow();
        }
    }

    @Test
    void sendsConfigAndAudioThenReceivesResponse() throws Exception {
        AtomicInteger receivedRequestCount = new AtomicInteger();
        AtomicReference<StreamingRecognizeRequest> configRequest = new AtomicReference<>();
        String serverName = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(serverName)
                .directExecutor()
                .addService(service(receivedRequestCount, configRequest))
                .build()
                .start();
        GoogleStreamingAsrClient client = new GoogleStreamingAsrClient(callConfig ->
                InProcessChannelBuilder.forName(callConfig.getEndpoint()).directExecutor().build());
        CountDownLatch completed = new CountDownLatch(1);
        GoogleStreamingAsrSession session = client.openSession(
                new GoogleGrpcCallConfig(serverName, "test-token", 10, false),
                new TestListener(completed)
        );

        session.start(new GoogleStreamingAsrStartRequest(
                "projects/demo/locations/global/recognizers/_", "latest_short", "en-US", 16_000, true,
                true, 10_000L, 1_500L));
        session.appendAudio(new byte[] {1, 2, 3});
        session.endInput();

        assertThat(completed.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(receivedRequestCount.get()).isEqualTo(2);
        assertThat(configRequest.get().getStreamingConfig().getStreamingFeatures().getEnableVoiceActivityEvents())
                .isTrue();
        assertThat(configRequest.get().getStreamingConfig().getStreamingFeatures().getVoiceActivityTimeout()
                .getSpeechStartTimeout().getSeconds()).isEqualTo(10);
        assertThat(configRequest.get().getStreamingConfig().getStreamingFeatures().getVoiceActivityTimeout()
                .getSpeechEndTimeout().getNanos()).isEqualTo(500_000_000);
    }

    private ServerServiceDefinition service(AtomicInteger receivedRequestCount,
                                            AtomicReference<StreamingRecognizeRequest> configRequest) {
        return ServerServiceDefinition.builder("google.cloud.speech.v2.Speech")
                .addMethod(GoogleStreamingAsrClient.STREAMING_RECOGNIZE_METHOD,
                        ServerCalls.asyncBidiStreamingCall(responseObserver -> new StreamObserver<>() {
                            @Override
                            public void onNext(StreamingRecognizeRequest request) {
                                receivedRequestCount.incrementAndGet();
                                if (request.hasStreamingConfig()) {
                                    configRequest.set(request);
                                }
                                if (request.hasAudio()) {
                                    responseObserver.onNext(StreamingRecognizeResponse.getDefaultInstance());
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

    private static class TestListener implements GoogleStreamingAsrListener {

        private final CountDownLatch completed;

        private TestListener(CountDownLatch completed) {
            this.completed = completed;
        }

        @Override
        public void onResponse(StreamingRecognizeResponse response) {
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
