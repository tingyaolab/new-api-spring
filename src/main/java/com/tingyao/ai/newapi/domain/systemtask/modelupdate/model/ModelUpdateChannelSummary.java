package com.tingyao.ai.newapi.domain.systemtask.modelupdate.model;

public class ModelUpdateChannelSummary {

    /** 渠道名称。 */
    private final String channelName;

    /** 待新增及自动新增模型数。 */
    private final int addCount;

    /** 待删除模型数。 */
    private final int removeCount;

    public ModelUpdateChannelSummary(String channelName, int addCount, int removeCount) {
        this.channelName = channelName;
        this.addCount = addCount;
        this.removeCount = removeCount;
    }

    public String getChannelName() {
        return channelName;
    }

    public int getAddCount() {
        return addCount;
    }

    public int getRemoveCount() {
        return removeCount;
    }
}
