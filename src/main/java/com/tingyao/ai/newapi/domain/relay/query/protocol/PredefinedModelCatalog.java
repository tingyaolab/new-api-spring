package com.tingyao.ai.newapi.domain.relay.query.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** 提供不依赖运行时渠道的预定义模型目录。 */
@Component
public class PredefinedModelCatalog {

    private final Set<String> modelNames;
    private final Map<String, String> owners;

    public PredefinedModelCatalog(DefaultModelRatioProvider defaultModelRatioProvider,
                                  ObjectMapper objectMapper) {
        try {
            JsonNode ratioRoot = objectMapper.readTree(defaultModelRatioProvider.getDefaultModelRatioJson());
            Set<String> loadedModelNames = new LinkedHashSet<>();
            ratioRoot.fieldNames().forEachRemaining(loadedModelNames::add);

            // 协议静态目录独立维护 Go adaptor 模型及真实 owner。
            Map<String, String> loadedOwners = new LinkedHashMap<>();
            JsonNode staticRoot = objectMapper.readTree(
                    PredefinedModelCatalog.class.getResourceAsStream("/defaults/relay_model_catalog.json"));
            staticRoot.fields().forEachRemaining(entry -> {
                loadedModelNames.add(entry.getKey());
                loadedOwners.put(entry.getKey(), entry.getValue().asText());
            });
            this.modelNames = Collections.unmodifiableSet(loadedModelNames);
            this.owners = Collections.unmodifiableMap(loadedOwners);
        } catch (Exception exception) {
            throw new IllegalStateException("Failed to load predefined model catalog", exception);
        }
    }

    public boolean contains(String modelName) {
        return modelName != null && modelNames.contains(modelName);
    }

    /** 返回 Go 静态模型目录对应的 adaptor owner。 */
    public String ownerOf(String modelName) {
        return owners.get(modelName);
    }

}
