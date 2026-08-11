package com.tingyao.ai.newapi.domain.relay.realtime.event;

/** 实时语音识别会话向上层输出的标准化事件。 */
public class RealtimeAsrEvent {

    private final RealtimeAsrEventType type;
    private final String transcript;
    private final Long offsetMillis;

    public RealtimeAsrEvent(RealtimeAsrEventType type, String transcript, Long offsetMillis) {
        this.type = type;
        this.transcript = transcript;
        this.offsetMillis = offsetMillis;
    }

    public RealtimeAsrEventType getType() {
        return type;
    }

    public String getTranscript() {
        return transcript;
    }

    public Long getOffsetMillis() {
        return offsetMillis;
    }
}
