package com.tingyao.ai.newapi.web.dto.checkin;

import lombok.Getter;

@Getter
public class CheckinStatusView {

    /** 签到功能是否启用 */
    private final boolean enabled;

    /** 单次最小奖励额度 */
    private final int minQuota;

    /** 单次最大奖励额度 */
    private final int maxQuota;

    /** 签到统计数据 */
    private final CheckinStatsView stats;

    public CheckinStatusView(boolean enabled, int minQuota, int maxQuota, CheckinStatsView stats) {
        this.enabled = enabled;
        this.minQuota = minQuota;
        this.maxQuota = maxQuota;
        this.stats = stats;
    }
}
