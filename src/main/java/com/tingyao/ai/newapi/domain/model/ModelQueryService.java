package com.tingyao.ai.newapi.domain.model;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.web.dto.model.ModelView;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class ModelQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;

    private final ModelRepository modelRepository;
    private final VendorRepository vendorRepository;

    public ModelQueryService(ModelRepository modelRepository, VendorRepository vendorRepository) {
        this.modelRepository = modelRepository;
        this.vendorRepository = vendorRepository;
    }

    public MetadataPageResult<ModelView> listModels(String vendor,
                                                    Integer status,
                                                    Integer syncOfficial,
                                                    int page,
                                                    int pageSize) {
        return queryModels(null, vendor, status, syncOfficial, page, pageSize);
    }

    public MetadataPageResult<ModelView> searchModels(String keyword,
                                                      String vendor,
                                                      Integer status,
                                                      Integer syncOfficial,
                                                      int page,
                                                      int pageSize) {
        return queryModels(keyword, vendor, status, syncOfficial, page, pageSize);
    }

    public ModelView getModel(Integer id) {
        ensurePersistenceAvailable();
        ModelEntity modelEntity = modelRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model not found"));
        return toView(modelEntity);
    }

    public Map<Integer, Long> getVendorCounts() {
        ensurePersistenceAvailable();
        return modelRepository.countByVendor();
    }

    private MetadataPageResult<ModelView> queryModels(String keyword,
                                                      String vendor,
                                                      Integer status,
                                                      Integer syncOfficial,
                                                      int page,
                                                      int pageSize) {
        ensurePersistenceAvailable();

        int normalizedPage = normalizePage(page);
        int normalizedPageSize = normalizePageSize(pageSize);
        List<Integer> vendorIds = resolveVendorIds(vendor);

        long total = modelRepository.countModels(
                normalizeText(keyword),
                vendorIds,
                status,
                syncOfficial
        );
        List<ModelView> items = modelRepository.searchModels(
                        normalizeText(keyword),
                        vendorIds,
                        status,
                        syncOfficial,
                        calculateOffset(normalizedPage, normalizedPageSize),
                        normalizedPageSize
                ).stream()
                .map(this::toView)
                .toList();
        return new MetadataPageResult<>(items, total, normalizedPage, normalizedPageSize);
    }

    private List<Integer> resolveVendorIds(String vendor) {
        String normalizedVendor = normalizeText(vendor);
        if (normalizedVendor == null) {
            return null;
        }
        if (normalizedVendor.chars().allMatch(Character::isDigit)) {
            return List.of(Integer.parseInt(normalizedVendor));
        }
        return vendorRepository.listIdsByNameKeyword(normalizedVendor);
    }

    ModelView toView(ModelEntity modelEntity) {
        // Step 09 第一轮先把管理闭环打通，增强字段后续再接 pricing/cache 真语义。
        return new ModelView(
                modelEntity.getId(),
                modelEntity.getModelName(),
                modelEntity.getDescription(),
                modelEntity.getIcon(),
                modelEntity.getTags(),
                modelEntity.getVendorId(),
                modelEntity.getEndpoints(),
                modelEntity.getStatus(),
                modelEntity.getSyncOfficial(),
                modelEntity.getNameRule(),
                modelEntity.getCreatedTime(),
                modelEntity.getUpdatedTime(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                0
        );
    }

    private int normalizePage(int page) {
        if (page < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "page must be greater than zero");
        }
        return page;
    }

    private int normalizePageSize(int pageSize) {
        if (pageSize < 1) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    private int calculateOffset(int page, int pageSize) {
        return (page - 1) * pageSize;
    }

    private String normalizeText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }

    private void ensurePersistenceAvailable() {
        if (!modelRepository.isPersistenceAvailable() || !vendorRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Model metadata persistence is not available");
        }
    }
}
