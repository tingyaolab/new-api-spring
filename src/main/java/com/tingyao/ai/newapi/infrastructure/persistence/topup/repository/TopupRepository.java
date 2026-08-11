package com.tingyao.ai.newapi.infrastructure.persistence.topup.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.mapper.TopupMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class TopupRepository {

    private final ObjectProvider<TopupMapper> topupMapperProvider;

    public TopupRepository(ObjectProvider<TopupMapper> topupMapperProvider) {
        this.topupMapperProvider = topupMapperProvider;
    }

    public void insert(TopupEntity topupEntity) {
        requireMapper().insert(topupEntity);
    }

    public void update(TopupEntity topupEntity) {
        requireMapper().updateById(topupEntity);
    }

    public boolean isPersistenceAvailable() {
        return topupMapperProvider.getIfAvailable() != null;
    }

    public Optional<TopupEntity> findByTradeNo(String tradeNo) {
        if (tradeNo == null || tradeNo.isBlank()) {
            return Optional.empty();
        }
        LambdaQueryWrapper<TopupEntity> queryWrapper = new LambdaQueryWrapper<TopupEntity>()
                .eq(TopupEntity::getTradeNo, tradeNo.trim())
                .last("LIMIT 1");
        return Optional.ofNullable(requireMapper().selectOne(queryWrapper));
    }

    public boolean markPendingCompleted(String tradeNo, long completedAt, Integer completedBy) {
        return requireMapper().markPendingCompleted(tradeNo, completedAt, completedBy) > 0;
    }

    public boolean markPendingEpayCompleted(String tradeNo, long completedAt, String paymentMethod) {
        return requireMapper().markPendingEpayCompleted(tradeNo, completedAt, paymentMethod) > 0;
    }

    public long countByUser(Integer userId, long createdAfter, String keyword) {
        LambdaQueryWrapper<TopupEntity> queryWrapper = buildUserQuery(userId, createdAfter, keyword);
        return requireMapper().selectCount(queryWrapper);
    }

    public List<TopupEntity> listByUser(Integer userId,
                                         long createdAfter,
                                         String keyword,
                                         int offset,
                                         int pageSize) {
        LambdaQueryWrapper<TopupEntity> queryWrapper = buildUserQuery(userId, createdAfter, keyword)
                .orderByDesc(TopupEntity::getId)
                .last("LIMIT " + offset + ", " + pageSize);
        return requireMapper().selectList(queryWrapper);
    }

    public long countAll(String keyword) {
        return requireMapper().selectCount(buildAdminQuery(keyword));
    }

    public List<TopupEntity> listAll(String keyword, int offset, int pageSize) {
        LambdaQueryWrapper<TopupEntity> queryWrapper = buildAdminQuery(keyword)
                .orderByDesc(TopupEntity::getId)
                .last("LIMIT " + offset + ", " + pageSize);
        return requireMapper().selectList(queryWrapper);
    }

    private LambdaQueryWrapper<TopupEntity> buildUserQuery(Integer userId, long createdAfter, String keyword) {
        LambdaQueryWrapper<TopupEntity> queryWrapper = new LambdaQueryWrapper<TopupEntity>()
                .eq(TopupEntity::getUserId, userId)
                .ge(TopupEntity::getCreateTime, createdAfter);
        applyKeyword(queryWrapper, keyword);
        return queryWrapper;
    }

    private LambdaQueryWrapper<TopupEntity> buildAdminQuery(String keyword) {
        LambdaQueryWrapper<TopupEntity> queryWrapper = new LambdaQueryWrapper<>();
        applyKeyword(queryWrapper, keyword);
        return queryWrapper;
    }

    private void applyKeyword(LambdaQueryWrapper<TopupEntity> queryWrapper, String keyword) {
        if (keyword != null && !keyword.isBlank()) {
            // 与 Go 一样把 LIKE 通配符视为订单号普通字符。
            String escapedKeyword = keyword.trim()
                    .replace("!", "!!")
                    .replace("%", "!%")
                    .replace("_", "!_");
            queryWrapper.apply("trade_no LIKE {0} ESCAPE '!'", "%" + escapedKeyword + "%");
        }
    }

    private TopupMapper requireMapper() {
        TopupMapper topupMapper = topupMapperProvider.getIfAvailable();
        if (topupMapper == null) {
            throw new IllegalStateException("Topup persistence is not available");
        }
        return topupMapper;
    }
}
