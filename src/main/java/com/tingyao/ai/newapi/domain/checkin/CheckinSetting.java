package com.tingyao.ai.newapi.domain.checkin;

/** 签到奖励配置 */
public class CheckinSetting {

    /** 单次最小奖励额度 */
    private final int minQuota;

    /** 单次最大奖励额度 */
    private final int maxQuota;

    public CheckinSetting(int minQuota, int maxQuota) {
        this.minQuota = minQuota;
        this.maxQuota = maxQuota;
    }

    public int getMinQuota() {
        return minQuota;
    }

    public int getMaxQuota() {
        return maxQuota;
    }
}
