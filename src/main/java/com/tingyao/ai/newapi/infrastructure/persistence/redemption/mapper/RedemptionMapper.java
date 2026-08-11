package com.tingyao.ai.newapi.infrastructure.persistence.redemption.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;

public interface RedemptionMapper extends BaseMapper<RedemptionEntity> {

    IPage<RedemptionEntity> selectAllPage(Page<RedemptionEntity> page);

    IPage<RedemptionEntity> searchPage(Page<RedemptionEntity> page,
                                       @Param("keyword") String keyword,
                                       @Param("keywordId") Integer keywordId,
                                       @Param("status") String status,
                                       @Param("now") long now);

    RedemptionEntity selectActiveByKeyForUpdate(@Param("key") String key);

    int markEnabledUsed(@Param("id") Integer id,
                        @Param("userId") Integer userId,
                        @Param("redeemedTime") long redeemedTime);

    int updateAdministrative(@Param("redemption") RedemptionEntity redemption);

    int softDeleteById(@Param("id") Integer id, @Param("deletedAt") LocalDateTime deletedAt);

    int softDeleteInvalid(@Param("now") long now, @Param("deletedAt") LocalDateTime deletedAt);
}
