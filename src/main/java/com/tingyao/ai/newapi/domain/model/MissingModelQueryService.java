package com.tingyao.ai.newapi.domain.model;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 查询已可路由但尚无元数据的模型。 */
@Service
public class MissingModelQueryService {

    private final AbilityRepository abilityRepository;
    private final ModelRepository modelRepository;

    public MissingModelQueryService(AbilityRepository abilityRepository, ModelRepository modelRepository) {
        this.abilityRepository = abilityRepository;
        this.modelRepository = modelRepository;
    }

    public List<String> listMissingModels() {
        if (!abilityRepository.isPersistenceAvailable() || !modelRepository.isPersistenceAvailable()) {
            return List.of();
        }
        List<String> enabledModels = abilityRepository.listDistinctEnabledModels();
        if (enabledModels.isEmpty()) {
            return List.of();
        }
        Set<String> existingNames = new LinkedHashSet<>(modelRepository.listModelNames(enabledModels));
        List<String> missingModels = new ArrayList<>();
        for (String modelName : enabledModels) {
            if (!existingNames.contains(modelName) && !missingModels.contains(modelName)) {
                missingModels.add(modelName);
            }
        }
        Collections.sort(missingModels);
        return missingModels;
    }
}
