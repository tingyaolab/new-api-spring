package com.tingyao.ai.newapi.web.dto.checkin;

import lombok.Getter;

@Getter
public class CheckinResultView {

    /** 本次签到奖励额度 */
    private final int quotaAwarded;

    /** 本次签到日期 */
    private final String checkinDate;

    public CheckinResultView(int quotaAwarded, String checkinDate) {
        this.quotaAwarded = quotaAwarded;
        this.checkinDate = checkinDate;
    }
}
