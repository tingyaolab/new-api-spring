package com.tingyao.ai.newapi.domain.model;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.VendorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.web.dto.model.VendorUpsertRequest;
import com.tingyao.ai.newapi.web.dto.model.VendorView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class VendorService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final int STATUS_ENABLED = 1;

    private final VendorRepository vendorRepository;

    public VendorService(VendorRepository vendorRepository) {
        this.vendorRepository = vendorRepository;
    }

    public MetadataPageResult<VendorView> listVendors(int page, int pageSize) {
        return queryVendors(null, page, pageSize);
    }

    public MetadataPageResult<VendorView> searchVendors(String keyword, int page, int pageSize) {
        return queryVendors(keyword, page, pageSize);
    }

    public VendorView getVendor(Integer id) {
        ensurePersistenceAvailable();
        VendorEntity vendorEntity = vendorRepository.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Vendor not found"));
        return toView(vendorEntity);
    }

    public VendorView createVendor(VendorUpsertRequest request) {
        ensurePersistenceAvailable();
        String name = requireVendorName(request.getName());
        ensureVendorNameAvailable(name, null);

        long now = Instant.now().getEpochSecond();
        VendorEntity vendorEntity = new VendorEntity();
        fillVendorEntity(vendorEntity, request, name, now);
        vendorEntity.setCreatedTime(now);
        vendorRepository.insert(vendorEntity);
        return toView(vendorEntity);
    }

    public VendorView updateVendor(VendorUpsertRequest request) {
        ensurePersistenceAvailable();
        Integer vendorId = requireVendorId(request.getId());
        VendorEntity vendorEntity = vendorRepository.findById(vendorId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Vendor not found"));

        String name = requireVendorName(request.getName());
        ensureVendorNameAvailable(name, vendorId);
        fillVendorEntity(vendorEntity, request, name, Instant.now().getEpochSecond());
        vendorRepository.update(vendorEntity);
        return toView(vendorEntity);
    }

    public void deleteVendor(Integer id) {
        ensurePersistenceAvailable();
        Integer vendorId = requireVendorId(id);
        if (vendorRepository.findById(vendorId).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Vendor not found");
        }
        vendorRepository.softDelete(vendorId, LocalDateTime.now());
    }

    private MetadataPageResult<VendorView> queryVendors(String keyword, int page, int pageSize) {
        ensurePersistenceAvailable();

        int normalizedPage = normalizePage(page);
        int normalizedPageSize = normalizePageSize(pageSize);
        String normalizedKeyword = normalizeNullableText(keyword);

        long total = vendorRepository.countVendors(normalizedKeyword);
        List<VendorView> items = vendorRepository.searchVendors(
                        normalizedKeyword,
                        calculateOffset(normalizedPage, normalizedPageSize),
                        normalizedPageSize
                ).stream()
                .map(this::toView)
                .toList();
        return new MetadataPageResult<>(items, total, normalizedPage, normalizedPageSize);
    }

    private void fillVendorEntity(VendorEntity vendorEntity,
                                  VendorUpsertRequest request,
                                  String name,
                                  long now) {
        vendorEntity.setName(name);
        vendorEntity.setDescription(normalizeNullableText(request.getDescription()));
        vendorEntity.setIcon(normalizeNullableText(request.getIcon()));
        vendorEntity.setStatus(request.getStatus() == null ? STATUS_ENABLED : request.getStatus());
        vendorEntity.setUpdatedTime(now);
    }

    private VendorView toView(VendorEntity vendorEntity) {
        return new VendorView(
                vendorEntity.getId(),
                vendorEntity.getName(),
                vendorEntity.getDescription(),
                vendorEntity.getIcon(),
                vendorEntity.getStatus(),
                vendorEntity.getCreatedTime(),
                vendorEntity.getUpdatedTime()
        );
    }

    private void ensureVendorNameAvailable(String name, Integer excludeVendorId) {
        if (vendorRepository.existsByName(name, excludeVendorId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vendor name already exists");
        }
    }

    private String requireVendorName(String name) {
        String normalizedName = normalizeNullableText(name);
        if (normalizedName == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vendor name must not be blank");
        }
        return normalizedName;
    }

    private Integer requireVendorId(Integer vendorId) {
        if (vendorId == null || vendorId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vendor id is required");
        }
        return vendorId;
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

    private String normalizeNullableText(String text) {
        if (text == null) {
            return null;
        }
        String trimmedText = text.trim();
        return trimmedText.isEmpty() ? null : trimmedText;
    }

    private void ensurePersistenceAvailable() {
        if (!vendorRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Vendor metadata persistence is not available");
        }
    }
}
