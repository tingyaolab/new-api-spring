package com.tingyao.ai.newapi.web.dto.checkin;

import lombok.Getter;

import java.util.List;

@Getter
public class CheckinStatsView {

    /** 累计获得额度 */
    private final long totalQuota;

    /** 累计签到次数 */
    private final long totalCheckins;

    /** 当前查询月份的签到次数 */
    private final int checkinCount;

    /** 今日是否已签到 */
    private final boolean checkedInToday;

    /** 当前查询月份的签到记录 */
    private final List<CheckinRecordView> records;

    public CheckinStatsView(long totalQuota,
                            long totalCheckins,
                            int checkinCount,
                            boolean checkedInToday,
                            List<CheckinRecordView> records) {
        this.totalQuota = totalQuota;
        this.totalCheckins = totalCheckins;
        this.checkinCount = checkinCount;
        this.checkedInToday = checkedInToday;
        this.records = records;
    }
}
