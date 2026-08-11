package com.tingyao.ai.newapi.domain.relay.google.transport;

import com.google.cloud.speech.v2.StreamingRecognizeResponse;

public interface GoogleStreamingAsrListener {

    void onResponse(StreamingRecognizeResponse response);

    void onError(Throwable throwable);

    void onCompleted();
}
