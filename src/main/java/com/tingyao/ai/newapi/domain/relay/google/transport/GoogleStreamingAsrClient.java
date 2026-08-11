package com.tingyao.ai.newapi.domain.relay.google.transport;

import com.google.cloud.speech.v2.ExplicitDecodingConfig;
import com.google.cloud.speech.v2.RecognitionConfig;
import com.google.cloud.speech.v2.RecognitionFeatures;
import com.google.cloud.speech.v2.StreamingRecognitionConfig;
import com.google.cloud.speech.v2.StreamingRecognitionFeatures;
import com.google.cloud.speech.v2.StreamingRecognizeRequest;
import com.google.cloud.speech.v2.StreamingRecognizeResponse;
import com.google.protobuf.Duration;
import com.google.protobuf.ByteString;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleStreamingAsrStartRequest;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import io.grpc.protobuf.ProtoUtils;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Google Speech v2 的低层 gRPC 双向流客户端，不使用 Google Cloud 高层 Client。 */
@Component
public class GoogleStreamingAsrClient {

    static final MethodDescriptor<StreamingRecognizeRequest, StreamingRecognizeResponse> STREAMING_RECOGNIZE_METHOD =
            MethodDescriptor.<StreamingRecognizeRequest, StreamingRecognizeResponse>newBuilder()
                    .setType(MethodDescriptor.MethodType.BIDI_STREAMING)
                    .setFullMethodName(MethodDescriptor.generateFullMethodName(
                            "google.cloud.speech.v2.Speech", "StreamingRecognize"))
                    .setRequestMarshaller(ProtoUtils.marshaller(StreamingRecognizeRequest.getDefaultInstance()))
                    .setResponseMarshaller(ProtoUtils.marshaller(StreamingRecognizeResponse.getDefaultInstance()))
                    .build();

    private final GoogleManagedChannelFactory managedChannelFactory;

    public GoogleStreamingAsrClient(GoogleManagedChannelFactory managedChannelFactory) {
        this.managedChannelFactory = managedChannelFactory;
    }

    public GoogleStreamingAsrSession openSession(GoogleGrpcCallConfig callConfig,
                                                 GoogleStreamingAsrListener listener) {
        validateCallConfig(callConfig);
        if (listener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming listener is required");
        }
        ManagedChannel managedChannel = managedChannelFactory.create(callConfig);
        Channel authenticatedChannel = attachAuthorization(managedChannel, callConfig.getAccessToken());
        CallOptions callOptions = CallOptions.DEFAULT.withDeadlineAfter(callConfig.getDeadlineSeconds(), TimeUnit.SECONDS);
        ClientCall<StreamingRecognizeRequest, StreamingRecognizeResponse> clientCall =
                authenticatedChannel.newCall(STREAMING_RECOGNIZE_METHOD, callOptions);
        return new Session(managedChannel, clientCall, listener);
    }

    private Channel attachAuthorization(ManagedChannel managedChannel, String accessToken) {
        Metadata metadata = new Metadata();
        Metadata.Key<String> authorization = Metadata.Key.of("authorization", Metadata.ASCII_STRING_MARSHALLER);
        metadata.put(authorization, "Bearer " + accessToken.trim());
        return ClientInterceptors.intercept(managedChannel, MetadataUtils.newAttachHeadersInterceptor(metadata));
    }

    private void validateCallConfig(GoogleGrpcCallConfig callConfig) {
        if (callConfig == null || isBlank(callConfig.getEndpoint()) || isBlank(callConfig.getAccessToken())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google gRPC endpoint and access token are required");
        }
        if (callConfig.getDeadlineSeconds() <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google gRPC deadline must be positive");
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static class Session implements GoogleStreamingAsrSession {

        private final ManagedChannel managedChannel;
        private final GoogleStreamingAsrListener listener;
        private final StreamObserver<StreamingRecognizeRequest> requestObserver;
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean inputClosed = new AtomicBoolean();
        private final AtomicBoolean terminal = new AtomicBoolean();

        private Session(ManagedChannel managedChannel,
                        ClientCall<StreamingRecognizeRequest, StreamingRecognizeResponse> clientCall,
                        GoogleStreamingAsrListener listener) {
            this.managedChannel = managedChannel;
            this.listener = listener;
            this.requestObserver = ClientCalls.asyncBidiStreamingCall(clientCall, new ResponseObserver());
        }

        @Override
        public void start(GoogleStreamingAsrStartRequest request) {
            validateStartRequest(request);
            if (!started.compareAndSet(false, true)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming ASR session is already started");
            }
            RecognitionConfig recognitionConfig = RecognitionConfig.newBuilder()
                    .setModel(request.getModel().trim())
                    .addLanguageCodes(request.getLanguageCode().trim())
                    .setFeatures(RecognitionFeatures.newBuilder().setEnableAutomaticPunctuation(true).build())
                    .setExplicitDecodingConfig(ExplicitDecodingConfig.newBuilder()
                            .setEncoding(ExplicitDecodingConfig.AudioEncoding.LINEAR16)
                            .setSampleRateHertz(request.getSampleRateHertz())
                            .setAudioChannelCount(1)
                            .build())
                    .build();
            StreamingRecognitionConfig streamingConfig = StreamingRecognitionConfig.newBuilder()
                    .setConfig(recognitionConfig)
                    .setStreamingFeatures(buildStreamingFeatures(request))
                    .build();
            requestObserver.onNext(StreamingRecognizeRequest.newBuilder()
                    .setRecognizer(request.getRecognizer().trim())
                    .setStreamingConfig(streamingConfig)
                    .build());
        }

        @Override
        public void appendAudio(byte[] audioBytes) {
            ensureStreaming();
            if (audioBytes == null || audioBytes.length == 0) {
                return;
            }
            requestObserver.onNext(StreamingRecognizeRequest.newBuilder()
                    .setAudio(ByteString.copyFrom(audioBytes))
                    .build());
        }

        @Override
        public void endInput() {
            if (inputClosed.compareAndSet(false, true)) {
                requestObserver.onCompleted();
            }
        }

        @Override
        public void close() {
            if (terminal.compareAndSet(false, true)) {
                requestObserver.onError(Status.CANCELLED.withDescription("Session closed by caller").asRuntimeException());
                shutdownChannel();
            }
        }

        private void ensureStreaming() {
            if (!started.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming ASR session is not started");
            }
            if (inputClosed.get() || terminal.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming ASR session is closed");
            }
        }

        private void validateStartRequest(GoogleStreamingAsrStartRequest request) {
            if (request == null || isBlank(request.getRecognizer()) || isBlank(request.getModel())
                    || isBlank(request.getLanguageCode()) || request.getSampleRateHertz() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming ASR start request is incomplete");
            }
            validateVoiceActivityTimeout(request.getSpeechBeginTimeoutMillis());
            validateVoiceActivityTimeout(request.getSpeechEndTimeoutMillis());
            if (!request.isVoiceActivityEventsEnabled()
                    && (request.getSpeechBeginTimeoutMillis() != null || request.getSpeechEndTimeoutMillis() != null)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                        "Google streaming ASR voice activity timeout requires voice activity events");
            }
        }

        /** VAD 必须在首包配置，后续音频帧不能修改流式识别特性。 */
        private StreamingRecognitionFeatures buildStreamingFeatures(GoogleStreamingAsrStartRequest request) {
            StreamingRecognitionFeatures.Builder featuresBuilder = StreamingRecognitionFeatures.newBuilder()
                    .setInterimResults(request.isInterimResults())
                    .setEnableVoiceActivityEvents(request.isVoiceActivityEventsEnabled());
            if (request.getSpeechBeginTimeoutMillis() == null && request.getSpeechEndTimeoutMillis() == null) {
                return featuresBuilder.build();
            }
            StreamingRecognitionFeatures.VoiceActivityTimeout.Builder timeoutBuilder =
                    StreamingRecognitionFeatures.VoiceActivityTimeout.newBuilder();
            if (request.getSpeechBeginTimeoutMillis() != null) {
                timeoutBuilder.setSpeechStartTimeout(toDuration(request.getSpeechBeginTimeoutMillis()));
            }
            if (request.getSpeechEndTimeoutMillis() != null) {
                timeoutBuilder.setSpeechEndTimeout(toDuration(request.getSpeechEndTimeoutMillis()));
            }
            return featuresBuilder.setVoiceActivityTimeout(timeoutBuilder.build()).build();
        }

        private Duration toDuration(long timeoutMillis) {
            return Duration.newBuilder()
                    .setSeconds(timeoutMillis / 1_000)
                    .setNanos((int) (timeoutMillis % 1_000) * 1_000_000)
                    .build();
        }

        private void validateVoiceActivityTimeout(Long timeoutMillis) {
            if (timeoutMillis != null && (timeoutMillis <= 500 || timeoutMillis >= 60_000)) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                        "Google streaming ASR voice activity timeout is invalid");
            }
        }

        private boolean isBlank(String value) {
            return value == null || value.isBlank();
        }

        private void shutdownChannel() {
            managedChannel.shutdownNow();
        }

        private class ResponseObserver implements StreamObserver<StreamingRecognizeResponse> {

            @Override
            public void onNext(StreamingRecognizeResponse response) {
                listener.onResponse(response);
            }

            @Override
            public void onError(Throwable throwable) {
                terminal.set(true);
                shutdownChannel();
                listener.onError(throwable);
            }

            @Override
            public void onCompleted() {
                terminal.set(true);
                shutdownChannel();
                listener.onCompleted();
            }
        }
    }
}
