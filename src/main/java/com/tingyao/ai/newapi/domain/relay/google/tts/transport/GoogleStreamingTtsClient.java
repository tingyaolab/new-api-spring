package com.tingyao.ai.newapi.domain.relay.google.tts.transport;

import com.google.cloud.texttospeech.v1.AudioEncoding;
import com.google.cloud.texttospeech.v1.StreamingAudioConfig;
import com.google.cloud.texttospeech.v1.StreamingSynthesisInput;
import com.google.cloud.texttospeech.v1.StreamingSynthesizeConfig;
import com.google.cloud.texttospeech.v1.StreamingSynthesizeRequest;
import com.google.cloud.texttospeech.v1.StreamingSynthesizeResponse;
import com.google.cloud.texttospeech.v1.VoiceSelectionParams;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.relay.google.model.GoogleGrpcCallConfig;
import com.tingyao.ai.newapi.domain.relay.google.transport.GoogleManagedChannelFactory;
import com.tingyao.ai.newapi.domain.relay.google.tts.model.GoogleStreamingTtsStartRequest;
import io.grpc.CallOptions;
import io.grpc.Channel;
import io.grpc.ClientCall;
import io.grpc.ClientInterceptors;
import io.grpc.ManagedChannel;
import io.grpc.Metadata;
import io.grpc.MethodDescriptor;
import io.grpc.Status;
import io.grpc.protobuf.ProtoUtils;
import io.grpc.stub.ClientCalls;
import io.grpc.stub.MetadataUtils;
import io.grpc.stub.StreamObserver;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Component;

/** Google Text-to-Speech v1 的低层 gRPC 双向流客户端，不使用 Google Cloud 高层 Client。 */
@Component
public class GoogleStreamingTtsClient {

    static final MethodDescriptor<StreamingSynthesizeRequest, StreamingSynthesizeResponse> STREAMING_SYNTHESIZE_METHOD =
            MethodDescriptor.<StreamingSynthesizeRequest, StreamingSynthesizeResponse>newBuilder()
                    .setType(MethodDescriptor.MethodType.BIDI_STREAMING)
                    .setFullMethodName(MethodDescriptor.generateFullMethodName(
                            "google.cloud.texttospeech.v1.TextToSpeech", "StreamingSynthesize"))
                    .setRequestMarshaller(ProtoUtils.marshaller(StreamingSynthesizeRequest.getDefaultInstance()))
                    .setResponseMarshaller(ProtoUtils.marshaller(StreamingSynthesizeResponse.getDefaultInstance()))
                    .build();

    private final GoogleManagedChannelFactory managedChannelFactory;

    public GoogleStreamingTtsClient(GoogleManagedChannelFactory managedChannelFactory) {
        this.managedChannelFactory = managedChannelFactory;
    }

    public GoogleStreamingTtsSession openSession(GoogleGrpcCallConfig callConfig,
                                                  GoogleStreamingTtsListener listener) {
        validateCallConfig(callConfig);
        if (listener == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS listener is required");
        }
        ManagedChannel managedChannel = managedChannelFactory.create(callConfig);
        Channel authenticatedChannel = attachAuthorization(managedChannel, callConfig.getAccessToken());
        CallOptions callOptions = CallOptions.DEFAULT.withDeadlineAfter(callConfig.getDeadlineSeconds(), TimeUnit.SECONDS);
        ClientCall<StreamingSynthesizeRequest, StreamingSynthesizeResponse> clientCall =
                authenticatedChannel.newCall(STREAMING_SYNTHESIZE_METHOD, callOptions);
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

    private static class Session implements GoogleStreamingTtsSession {

        private final ManagedChannel managedChannel;
        private final GoogleStreamingTtsListener listener;
        private final StreamObserver<StreamingSynthesizeRequest> requestObserver;
        private final AtomicBoolean started = new AtomicBoolean();
        private final AtomicBoolean inputClosed = new AtomicBoolean();
        private final AtomicBoolean terminal = new AtomicBoolean();

        private Session(ManagedChannel managedChannel,
                        ClientCall<StreamingSynthesizeRequest, StreamingSynthesizeResponse> clientCall,
                        GoogleStreamingTtsListener listener) {
            this.managedChannel = managedChannel;
            this.listener = listener;
            this.requestObserver = ClientCalls.asyncBidiStreamingCall(clientCall, new ResponseObserver());
        }

        @Override
        public void start(GoogleStreamingTtsStartRequest request) {
            validateStartRequest(request);
            if (!started.compareAndSet(false, true)) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming TTS session is already started");
            }
            requestObserver.onNext(StreamingSynthesizeRequest.newBuilder()
                    .setStreamingConfig(buildStreamingConfig(request))
                    .build());
        }

        @Override
        public void appendText(String text) {
            ensureStreaming();
            if (isBlank(text)) {
                return;
            }
            requestObserver.onNext(StreamingSynthesizeRequest.newBuilder()
                    .setInput(StreamingSynthesisInput.newBuilder().setText(text).build())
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

        /** 首包确定发音人和 PCM 格式，后续请求只能发送待合成文本。 */
        private StreamingSynthesizeConfig buildStreamingConfig(GoogleStreamingTtsStartRequest request) {
            VoiceSelectionParams.Builder voice = VoiceSelectionParams.newBuilder()
                    .setLanguageCode(request.getLanguageCode().trim())
                    .setName(request.getVoiceName().trim());
            if (!isBlank(request.getModelName())) {
                voice.setModelName(request.getModelName().trim());
            }
            StreamingAudioConfig audioConfig = StreamingAudioConfig.newBuilder()
                    .setAudioEncoding(AudioEncoding.PCM)
                    .setSampleRateHertz(request.getSampleRateHertz())
                    .setSpeakingRate(request.getSpeakingRate())
                    .build();
            return StreamingSynthesizeConfig.newBuilder()
                    .setVoice(voice.build())
                    .setStreamingAudioConfig(audioConfig)
                    .build();
        }

        private void ensureStreaming() {
            if (!started.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming TTS session is not started");
            }
            if (inputClosed.get() || terminal.get()) {
                throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Google streaming TTS session is closed");
            }
        }

        private void validateStartRequest(GoogleStreamingTtsStartRequest request) {
            if (request == null || isBlank(request.getLanguageCode()) || isBlank(request.getVoiceName())
                    || request.getSampleRateHertz() <= 0
                    || request.getSpeakingRate() <= 0) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Google streaming TTS start request is incomplete");
            }
        }

        private boolean isBlank(String value) {
            return value == null || value.isBlank();
        }

        private void shutdownChannel() {
            managedChannel.shutdownNow();
        }

        private class ResponseObserver implements StreamObserver<StreamingSynthesizeResponse> {

            @Override
            public void onNext(StreamingSynthesizeResponse response) {
                listener.onAudioChunk(response.getAudioContent().toByteArray());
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
