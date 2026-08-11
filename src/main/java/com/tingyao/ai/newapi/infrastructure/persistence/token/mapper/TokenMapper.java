package com.tingyao.ai.newapi.infrastructure.persistence.token.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import org.apache.ibatis.annotations.Param;

public interface TokenMapper extends BaseMapper<TokenEntity> {

    int reserveQuota(@Param("tokenId") Integer tokenId, @Param("quota") int quota);

    int refundQuota(@Param("tokenId") Integer tokenId, @Param("quota") int quota);
}
