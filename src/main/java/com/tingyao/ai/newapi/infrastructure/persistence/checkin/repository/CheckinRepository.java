package com.tingyao.ai.newapi.infrastructure.persistence.checkin.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.entity.CheckinEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.mapper.CheckinMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class CheckinRepository {

    private final ObjectProvider<CheckinMapper> checkinMapperProvider;

    public CheckinRepository(ObjectProvider<CheckinMapper> checkinMapperProvider) {
        this.checkinMapperProvider = checkinMapperProvider;
    }

    public boolean isPersistenceAvailable() {
        return checkinMapperProvider.getIfAvailable() != null;
    }

    /** 按日期字符串边界读取月度记录 */
    public List<CheckinEntity> listByUserIdAndDateRange(Integer userId, String startDate, String endDate) {
        CheckinMapper checkinMapper = checkinMapperProvider.getIfAvailable();
        if (checkinMapper == null || userId == null) {
            return List.of();
        }

        LambdaQueryWrapper<CheckinEntity> queryWrapper = new LambdaQueryWrapper<CheckinEntity>()
                .eq(CheckinEntity::getUserId, userId)
                .ge(CheckinEntity::getCheckinDate, startDate)
                .le(CheckinEntity::getCheckinDate, endDate)
                .orderByDesc(CheckinEntity::getCheckinDate);
        return checkinMapper.selectList(queryWrapper);
    }

    /** 查询用户指定日期是否已签到 */
    public boolean hasCheckedInOn(Integer userId, String checkinDate) {
        CheckinMapper checkinMapper = checkinMapperProvider.getIfAvailable();
        if (checkinMapper == null || userId == null || checkinDate == null) {
            return false;
        }

        LambdaQueryWrapper<CheckinEntity> queryWrapper = new LambdaQueryWrapper<CheckinEntity>()
                .eq(CheckinEntity::getUserId, userId)
                .eq(CheckinEntity::getCheckinDate, checkinDate);
        return checkinMapper.selectCount(queryWrapper) > 0;
    }

    public long countByUserId(Integer userId) {
        CheckinMapper checkinMapper = checkinMapperProvider.getIfAvailable();
        if (checkinMapper == null || userId == null) {
            return 0L;
        }
        return checkinMapper.selectCount(new LambdaQueryWrapper<CheckinEntity>()
                .eq(CheckinEntity::getUserId, userId));
    }

    /** 汇总用户历史奖励额度 */
    public long sumQuotaByUserId(Integer userId) {
        CheckinMapper checkinMapper = checkinMapperProvider.getIfAvailable();
        if (checkinMapper == null || userId == null) {
            return 0L;
        }
        return checkinMapper.sumQuotaByUserId(userId);
    }

    /** 写入记录时由数据库唯一键兜底并发防重 */
    public boolean insert(CheckinEntity checkinEntity) {
        CheckinMapper checkinMapper = checkinMapperProvider.getIfAvailable();
        if (checkinMapper == null || checkinEntity == null) {
            return false;
        }
        return checkinMapper.insert(checkinEntity) > 0;
    }
}
