package com.tingyao.ai.newapi.web.dto.checkin;

import lombok.Getter;

@Getter
public class CheckinRecordView {

    /** 签到日期 */
    private final String checkinDate;

    /** 当日奖励额度 */
    private final int quotaAwarded;

    public CheckinRecordView(String checkinDate, int quotaAwarded) {
        this.checkinDate = checkinDate;
        this.quotaAwarded = quotaAwarded;
    }
}
