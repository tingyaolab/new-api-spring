package com.tingyao.ai.newapi.domain.channel;

/** 渠道能力全量重建的统计结果。 */
public class ChannelAbilityRepairResult {

    private final int success;
    private final int fails;

    public ChannelAbilityRepairResult(int success, int fails) {
        this.success = success;
        this.fails = fails;
    }

    public int getSuccess() {
        return success;
    }

    public int getFails() {
        return fails;
    }
}
