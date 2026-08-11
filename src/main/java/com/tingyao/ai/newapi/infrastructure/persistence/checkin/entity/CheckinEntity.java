package com.tingyao.ai.newapi.infrastructure.persistence.checkin.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("checkins")
public class CheckinEntity {

    /** 签到记录 ID */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 签到用户 ID */
    private Integer userId;

    /** 签到日期，格式为 YYYY-MM-DD */
    private String checkinDate;

    /** 本次获得额度 */
    private Integer quotaAwarded;

    /** 创建时间戳 */
    private Long createdAt;
}
