package com.tingyao.ai.newapi.domain.channel.multikey;

/** 单个 Key 的脱敏状态。 */
public class ChannelMultiKeyStatusItem {

    private final int index;
    private final int status;
    private final Long disabledTime;
    private final String reason;
    private final String keyPreview;

    public ChannelMultiKeyStatusItem(int index, int status, Long disabledTime, String reason, String keyPreview) {
        this.index = index;
        this.status = status;
        this.disabledTime = disabledTime;
        this.reason = reason;
        this.keyPreview = keyPreview;
    }

    public int getIndex() {
        return index;
    }

    public int getStatus() {
        return status;
    }

    public Long getDisabledTime() {
        return disabledTime;
    }

    public String getReason() {
        return reason;
    }

    public String getKeyPreview() {
        return keyPreview;
    }
}
