package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderSummary;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class TopupOrderQueryService {

    private static final long USER_QUERY_WINDOW_SECONDS = 30L * 24 * 60 * 60;
    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final TopupRepository topupRepository;

    public TopupOrderQueryService(TopupRepository topupRepository) {
        this.topupRepository = topupRepository;
    }

    /** 用户只可查询近 30 天的充值记录，与 Go 查询窗口保持一致。 */
    public MetadataPageResult<TopupOrderSummary> listForUser(Integer userId,
                                                              String keyword,
                                                              Integer page,
                                                              Integer pageSize) {
        requirePersistence();
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        TopupPage topupPage = normalizePage(page, pageSize);
        long cutoff = Instant.now().getEpochSecond() - USER_QUERY_WINDOW_SECONDS;
        String normalizedKeyword = normalizeKeyword(keyword);
        long total = topupRepository.countByUser(userId, cutoff, normalizedKeyword);
        List<TopupEntity> entities = topupRepository.listByUser(userId, cutoff, normalizedKeyword,
                topupPage.getOffset(), topupPage.getPageSize());
        return toPageResult(entities, total, topupPage);
    }

    public MetadataPageResult<TopupOrderSummary> listForAdmin(String keyword, Integer page, Integer pageSize) {
        requirePersistence();
        TopupPage topupPage = normalizePage(page, pageSize);
        String normalizedKeyword = normalizeKeyword(keyword);
        long total = topupRepository.countAll(normalizedKeyword);
        List<TopupEntity> entities = topupRepository.listAll(normalizedKeyword,
                topupPage.getOffset(), topupPage.getPageSize());
        return toPageResult(entities, total, topupPage);
    }

    private MetadataPageResult<TopupOrderSummary> toPageResult(List<TopupEntity> entities,
                                                                 long total,
                                                                 TopupPage topupPage) {
        List<TopupOrderSummary> items = new ArrayList<>(entities.size());
        for (TopupEntity entity : entities) {
            items.add(new TopupOrderSummary(
                    entity.getId(),
                    entity.getUserId(),
                    entity.getAmount(),
                    entity.getMoney(),
                    entity.getTradeNo(),
                    entity.getPaymentMethod(),
                    entity.getPaymentProvider(),
                    entity.getCreateTime(),
                    entity.getCompleteTime(),
                    entity.getStatus()
            ));
        }
        return new MetadataPageResult<>(items, total, topupPage.getPage(), topupPage.getPageSize());
    }

    private TopupPage normalizePage(Integer page, Integer pageSize) {
        int normalizedPage = page == null || page <= 0 ? DEFAULT_PAGE : page;
        int normalizedPageSize = pageSize == null || pageSize <= 0
                ? DEFAULT_PAGE_SIZE
                : Math.min(pageSize, MAX_PAGE_SIZE);
        // 限制偏移量，避免分页乘法溢出后进入错误范围。
        long offset = (long) (normalizedPage - 1) * normalizedPageSize;
        if (offset > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Page offset exceeds supported range");
        }
        return new TopupPage(normalizedPage, normalizedPageSize, (int) offset);
    }

    private String normalizeKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword.trim();
    }

    private void requirePersistence() {
        if (!topupRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Topup persistence is not available");
        }
    }

    private static class TopupPage {

        private final int page;
        private final int pageSize;
        private final int offset;

        private TopupPage(int page, int pageSize, int offset) {
            this.page = page;
            this.pageSize = pageSize;
            this.offset = offset;
        }

        private int getPage() {
            return page;
        }

        private int getPageSize() {
            return pageSize;
        }

        private int getOffset() {
            return offset;
        }
    }
}
