package com.tingyao.ai.newapi.infrastructure.persistence.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface UserMapper extends BaseMapper<UserEntity> {

    UserEntity selectByIdForUpdate(@Param("userId") Integer userId);

    int reserveQuota(@Param("userId") Integer userId, @Param("quota") int quota);

    int refundQuota(@Param("userId") Integer userId, @Param("quota") int quota);

    int increaseQuota(@Param("userId") Integer userId, @Param("quota") int quota);

    int adjustQuota(@Param("userId") Integer userId, @Param("quotaDelta") int quotaDelta);

    int increaseRequestCount(@Param("userId") Integer userId, @Param("count") long count);

    int updateSetting(@Param("userId") Integer userId, @Param("setting") String setting);

    int decreaseQuota(@Param("userId") Integer userId, @Param("quota") int quota);

    int updateGroup(@Param("userId") Integer userId, @Param("userGroup") String userGroup);

    int updatePassword(@Param("userId") Integer userId, @Param("passwordHash") String passwordHash);

    List<Integer> selectIdsByEmailForUpdate(@Param("email") String email);

    long countByNormalizedEmailExcludingUser(@Param("email") String email, @Param("userId") Integer userId);

    int updateEmail(@Param("userId") Integer userId, @Param("email") String email);
}
