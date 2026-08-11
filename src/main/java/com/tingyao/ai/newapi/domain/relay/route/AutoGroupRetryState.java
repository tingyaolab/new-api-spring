package com.tingyao.ai.newapi.domain.relay.route;

/** auto 分组请求的可变重试位置；一个请求实例只创建一个。 */
public class AutoGroupRetryState {

    private int groupIndex;
    private int groupRetryIndex;

    public int getGroupIndex() {
        return groupIndex;
    }

    public int getGroupRetryIndex() {
        return groupRetryIndex;
    }

    public void moveToNextGroup() {
        groupIndex++;
        groupRetryIndex = 0;
    }

    public void increaseGroupRetry() {
        groupRetryIndex++;
    }

    public void resetGroupRetry() {
        groupRetryIndex = 0;
    }
}
