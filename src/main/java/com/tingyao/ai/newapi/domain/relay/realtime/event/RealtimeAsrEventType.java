package com.tingyao.ai.newapi.domain.relay.realtime.event;

/** 实时语音识别会话的标准化事件类型。 */
public enum RealtimeAsrEventType {

    SPEECH_STARTED,
    SPEECH_STOPPED,
    TRANSCRIPT_PARTIAL,
    TRANSCRIPT_FINAL
}
