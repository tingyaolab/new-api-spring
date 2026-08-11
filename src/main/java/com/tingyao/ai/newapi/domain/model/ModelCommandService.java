package com.tingyao.ai.newapi.domain.model;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.web.dto.model.ModelUpsertRequest;
import com.tingyao.ai.newapi.web.dto.model.ModelView;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;

@Service
public class ModelCommandService {

    private static final int STATUS_ENABLED = 1;
    private static final int SYNC_OFFICIAL_ENABLED = 1;
    private static final int NAME_RULE_EXACT = 0;

    private final ModelRepository modelRepository;
    private final VendorRepository vendorRepository;
    private final ModelQueryService modelQueryService;
    private final PricingMetadataService pricingMetadataService;

    public ModelCommandService(ModelRepository modelRepository,
                               VendorRepository vendorRepository,
                               ModelQueryService modelQueryService,
                               PricingMetadataService pricingMetadataService) {
        this.modelRepository = modelRepository;
        this.vendorRepository = vendorRepository;
        this.modelQueryService = modelQueryService;
        this.pricingMetadataService = pricingMetadataService;
    }

    public ModelView createModel(ModelUpsertRequest request) {
        ensurePersistenceAvailable();
        String modelName = requireModelName(request.getModelName());
        ensureModelNameAvailable(modelName, null);

        long now = Instant.now().getEpochSecond();
        ModelEntity modelEntity = new ModelEntity();
        fillModelEntity(modelEntity, request, modelName, now);
        modelEntity.setCreatedTime(now);
        modelRepository.insert(modelEntity);

        pricingMetadataService.refreshPricing();
        return modelQueryService.toView(modelEntity);
    }

    public ModelView updateModel(ModelUpsertRequest request, boolean statusOnly) {
        ensurePersistenceAvailable();
        Integer modelId = requireModelId(request.getId());
        ModelEntity modelEntity = modelRepository.findById(modelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Model not found"));

        long now = Instant.now().getEpochSecond();
        if (statusOnly) {
            modelEntity.setStatus(defaultStatus(request.getStatus()));
            modelEntity.setUpdatedTime(now);
        } else {
            String modelName = requireModelName(request.getModelName());
            ensureModelNameAvailable(modelName, modelId);
            fillModelEntity(modelEntity, request, modelName, now);
        }

        modelRepository.update(modelEntity);
        pricingMetadataService.refreshPricing();
        return modelQueryService.toView(modelEntity);
    }

    public void deleteModel(Integer id) {
        ensurePersistenceAvailable();
        Integer modelId = requireModelId(id);
        if (modelRepository.findById(modelId).isEmpty()) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Model not found");
        }

        modelRepository.softDelete(modelId, LocalDateTime.now());
        pricingMetadataService.refreshPricing();
    }

    private void fillModelEntity(ModelEntity modelEntity,
                                 ModelUpsertRequest request,
                                 String modelName,
                                 long now) {
        validateVendor(request.getVendorId());
        modelEntity.setModelName(modelName);
        modelEntity.setDescription(normalizeNullableText(request.getDescription()));
        modelEntity.setIcon(normalizeNullableText(request.getIcon()));
        modelEntity.setTags(normalizeNullableText(request.getTags()));
        modelEntity.setVendorId(request.getVendorId());
        modelEntity.setEndpoints(normalizeNullableText(request.getEndpoints()));
        modelEntity.setStatus(defaultStatus(request.getStatus()));
        modelEntity.setSyncOfficial(defaultSyncOfficial(request.getSyncOfficial()));
        modelEntity.setNameRule(defaultNameRule(request.getNameRule()));
        modelEntity.setUpdatedTime(now);
    }

    private void validateVendor(Integer vendorId) {
        if (vendorId == null) {
            return;
        }
        if (vendorRepository.findById(vendorId).isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Vendor not found");
        }
    }

    private void ensureModelNameAvailable(String modelName, Integer excludeModelId) {
        if (modelRepository.existsByModelName(modelName, excludeModelId)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model name already exists");
        }
    }

    private String requireModelName(String modelName) {
        String normalizedModelName = normalizeNullableText(modelName);
        if (normalizedModelName == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model name must not be blank");
        }
        return normalizedModelName;
    }

    private Integer requireModelId(Integer modelId) {
        if (modelId == null || modelId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Model id is required");
        }
        return modelId;
    }

    private Integer defaultStatus(Integer status) {
        return status == null ? STATUS_ENABLED : status;
    }

    private Integer defaultSyncOfficial(Integer syncOfficial) {
        return syncOfficial == null ? SYNC_OFFICIAL_ENABLED : syncOfficial;
    }

    private Integer defaultNameRule(Integer nameRule) {
        return nameRule == null ? NAME_RULE_EXACT : nameRule;
    }

    private String normalizeNullableText(String text) {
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
