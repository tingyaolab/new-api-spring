package com.tingyao.ai.newapi.domain.payment.redemption;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionSummary;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.repository.RedemptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** 查询兑换码列表、筛选结果和单条详情。 */
@Service
public class RedemptionQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 100;

    private final RedemptionRepository redemptionRepository;

    public RedemptionQueryService(RedemptionRepository redemptionRepository) {
        this.redemptionRepository = redemptionRepository;
    }

    @Transactional(readOnly = true)
    public MetadataPageResult<RedemptionSummary> listAll(Integer page, Integer pageSize) {
        ensurePersistenceAvailable();
        Page<RedemptionEntity> queryPage = createPage(page, pageSize);
        IPage<RedemptionEntity> result = redemptionRepository.listAll(queryPage);
        return toPageResult(result, queryPage);
    }

    @Transactional(readOnly = true)
    public MetadataPageResult<RedemptionSummary> search(String keyword,
                                                         String status,
                                                         Integer page,
                                                         Integer pageSize) {
        ensurePersistenceAvailable();
        Page<RedemptionEntity> queryPage = createPage(page, pageSize);
        IPage<RedemptionEntity> result = redemptionRepository.search(
                queryPage, keyword, parseKeywordId(keyword), status, Instant.now().getEpochSecond());
        return toPageResult(result, queryPage);
    }

    @Transactional(readOnly = true)
    public RedemptionSummary getById(Integer id) {
        ensurePersistenceAvailable();
        if (id == null || id == 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Redemption code id must not be zero");
        }
        RedemptionEntity redemptionEntity = redemptionRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Redemption code was not found"));
        return toSummary(redemptionEntity);
    }

    private Page<RedemptionEntity> createPage(Integer page, Integer pageSize) {
        int normalizedPage = page == null || page <= 0 ? DEFAULT_PAGE : page;
        int normalizedPageSize = pageSize == null || pageSize == 0
                ? DEFAULT_PAGE_SIZE
                : Math.min(pageSize, MAX_PAGE_SIZE);
        if (normalizedPageSize < 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Page size must not be negative");
        }
        return new Page<>(normalizedPage, normalizedPageSize);
    }

    private Integer parseKeywordId(String keyword) {
        if (keyword == null || keyword.isEmpty()) {
            return null;
        }
        try {
            return Integer.valueOf(keyword);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private MetadataPageResult<RedemptionSummary> toPageResult(IPage<RedemptionEntity> result,
                                                                 Page<RedemptionEntity> queryPage) {
        List<RedemptionSummary> items = new ArrayList<>(result.getRecords().size());
        for (RedemptionEntity redemptionEntity : result.getRecords()) {
            items.add(toSummary(redemptionEntity));
        }
        return new MetadataPageResult<>(items, result.getTotal(),
                Math.toIntExact(queryPage.getCurrent()), Math.toIntExact(queryPage.getSize()));
    }

    private RedemptionSummary toSummary(RedemptionEntity redemptionEntity) {
        return new RedemptionSummary(
                redemptionEntity.getId(),
                redemptionEntity.getUserId(),
                redemptionEntity.getKey(),
                redemptionEntity.getStatus(),
                redemptionEntity.getName(),
                redemptionEntity.getQuota(),
                redemptionEntity.getCreatedTime(),
                redemptionEntity.getRedeemedTime(),
                redemptionEntity.getUsedUserId(),
                redemptionEntity.getExpiredTime()
        );
    }

    private void ensurePersistenceAvailable() {
        if (!redemptionRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Redemption persistence is not available");
        }
    }
}
