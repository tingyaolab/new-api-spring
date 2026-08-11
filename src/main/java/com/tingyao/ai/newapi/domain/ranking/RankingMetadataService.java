package com.tingyao.ai.newapi.domain.ranking;

import com.tingyao.ai.newapi.domain.ranking.model.RankingModelMetadata;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.VendorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 从模型元数据构建排行榜供应商映射。 */
@Service
public class RankingMetadataService {

    private static final int NAME_RULE_EXACT = 0;
    private static final int NAME_RULE_PREFIX = 1;
    private static final int NAME_RULE_CONTAINS = 2;
    private static final int NAME_RULE_SUFFIX = 3;
    private static final String UNKNOWN_VENDOR = "Unknown";

    private final ModelRepository modelRepository;
    private final VendorRepository vendorRepository;

    public RankingMetadataService(ModelRepository modelRepository, VendorRepository vendorRepository) {
        this.modelRepository = modelRepository;
        this.vendorRepository = vendorRepository;
    }

    public Map<String, RankingModelMetadata> resolveMetadata(Collection<String> modelNames) {
        if (modelNames == null || modelNames.isEmpty()) {
            return Map.of();
        }

        // 先批量加载模型和供应商，避免逐模型查询数据库。
        List<ModelEntity> models = modelRepository.listEnabledMetadata();
        Map<Integer, VendorEntity> vendors = indexVendors(vendorRepository.listMetadata());
        Map<String, ModelEntity> exactModels = new LinkedHashMap<>();
        List<ModelEntity> prefixModels = new ArrayList<>();
        List<ModelEntity> suffixModels = new ArrayList<>();
        List<ModelEntity> containsModels = new ArrayList<>();
        classifyModels(models, exactModels, prefixModels, suffixModels, containsModels);

        Map<String, RankingModelMetadata> result = new LinkedHashMap<>();
        for (String modelName : modelNames) {
            ModelEntity metadata = findMetadata(
                    modelName, exactModels, prefixModels, suffixModels, containsModels);
            result.put(modelName, toRankingMetadata(metadata, vendors));
        }
        return result;
    }

    private Map<Integer, VendorEntity> indexVendors(List<VendorEntity> vendors) {
        Map<Integer, VendorEntity> result = new LinkedHashMap<>();
        for (VendorEntity vendor : vendors) {
            if (vendor.getId() != null) {
                result.put(vendor.getId(), vendor);
            }
        }
        return result;
    }

    private void classifyModels(List<ModelEntity> models,
                                Map<String, ModelEntity> exactModels,
                                List<ModelEntity> prefixModels,
                                List<ModelEntity> suffixModels,
                                List<ModelEntity> containsModels) {
        for (ModelEntity model : models) {
            if (model.getModelName() == null || model.getModelName().isBlank()) {
                continue;
            }
            int nameRule = model.getNameRule() == null ? NAME_RULE_EXACT : model.getNameRule();
            if (nameRule == NAME_RULE_EXACT) {
                exactModels.put(model.getModelName(), model);
            } else if (nameRule == NAME_RULE_PREFIX) {
                prefixModels.add(model);
            } else if (nameRule == NAME_RULE_SUFFIX) {
                suffixModels.add(model);
            } else if (nameRule == NAME_RULE_CONTAINS) {
                containsModels.add(model);
            }
        }
    }

    private ModelEntity findMetadata(String modelName,
                                     Map<String, ModelEntity> exactModels,
                                     List<ModelEntity> prefixModels,
                                     List<ModelEntity> suffixModels,
                                     List<ModelEntity> containsModels) {
        // 匹配优先级严格保持 Go 的 exact、prefix、suffix、contains 顺序。
        ModelEntity exactModel = exactModels.get(modelName);
        if (exactModel != null) {
            return exactModel;
        }
        ModelEntity prefixModel = findByRule(modelName, prefixModels, NAME_RULE_PREFIX);
        if (prefixModel != null) {
            return prefixModel;
        }
        ModelEntity suffixModel = findByRule(modelName, suffixModels, NAME_RULE_SUFFIX);
        if (suffixModel != null) {
            return suffixModel;
        }
        return findByRule(modelName, containsModels, NAME_RULE_CONTAINS);
    }

    private ModelEntity findByRule(String modelName, List<ModelEntity> candidates, int rule) {
        for (ModelEntity candidate : candidates) {
            String pattern = candidate.getModelName();
            if (rule == NAME_RULE_PREFIX && modelName.startsWith(pattern)) {
                return candidate;
            }
            if (rule == NAME_RULE_SUFFIX && modelName.endsWith(pattern)) {
                return candidate;
            }
            if (rule == NAME_RULE_CONTAINS && modelName.contains(pattern)) {
                return candidate;
            }
        }
        return null;
    }

    private RankingModelMetadata toRankingMetadata(ModelEntity model, Map<Integer, VendorEntity> vendors) {
        if (model == null || model.getVendorId() == null) {
            return new RankingModelMetadata(UNKNOWN_VENDOR, "");
        }
        VendorEntity vendor = vendors.get(model.getVendorId());
        if (vendor == null || vendor.getName() == null || vendor.getName().isBlank()) {
            return new RankingModelMetadata(UNKNOWN_VENDOR, "");
        }
        return new RankingModelMetadata(vendor.getName(), normalizeIcon(vendor.getIcon()));
    }

    private String normalizeIcon(String icon) {
        return icon == null ? "" : icon;
    }
}
