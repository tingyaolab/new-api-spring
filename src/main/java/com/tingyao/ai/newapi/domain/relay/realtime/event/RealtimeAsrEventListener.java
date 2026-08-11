package com.tingyao.ai.newapi.domain.relay.realtime.event;

/** 接收标准化实时语音识别事件。 */
public interface RealtimeAsrEventListener {

    void onEvent(RealtimeAsrEvent event);

    void onError(Throwable throwable);

    void onCompleted();
}
