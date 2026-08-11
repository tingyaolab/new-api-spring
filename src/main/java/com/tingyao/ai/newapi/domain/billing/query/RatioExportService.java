package com.tingyao.ai.newapi.domain.billing.query;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.model.RatioExportSnapshot;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** 构建允许匿名导出的倍率白名单。 */
@Service
public class RatioExportService {

    private static final String DEFAULT_COMPLETION_RATIO =
            "{\"gpt-4-gizmo-*\":2,\"gpt-4o-gizmo-*\":3,\"gpt-4-all\":2,\"gpt-image-1\":8}";

    private final OptionService optionService;
    private final DefaultModelRatioProvider defaultModelRatioProvider;
    private final ObjectMapper objectMapper;

    public RatioExportService(OptionService optionService,
                              DefaultModelRatioProvider defaultModelRatioProvider,
                              ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.defaultModelRatioProvider = defaultModelRatioProvider;
        this.objectMapper = objectMapper;
    }

    public boolean isExposeEnabled() {
        return Boolean.parseBoolean(optionService.getValue("ExposeRatioEnabled").orElse("false"));
    }

    public RatioExportSnapshot getExposedData() {
        return new RatioExportSnapshot(
                readModelRatio(),
                readRatio("CompletionRatio", DEFAULT_COMPLETION_RATIO),
                readRatio("CacheRatio", "{}"),
                readRatio("CreateCacheRatio", "{}"),
                readRatio("ModelPrice", "{}")
        );
    }

    private Map<String, BigDecimal> readModelRatio() {
        Map<String, BigDecimal> ratios = readRatio("ModelRatio", defaultModelRatioProvider.getDefaultModelRatioJson());
        if (ratios.isEmpty()) {
            return readJson(defaultModelRatioProvider.getDefaultModelRatioJson(), "ModelRatio");
        }
        return ratios;
    }

    private Map<String, BigDecimal> readRatio(String optionKey, String defaultJson) {
        return readJson(optionService.getValue(optionKey).orElse(defaultJson), optionKey);
    }

    private Map<String, BigDecimal> readJson(String json, String optionKey) {
        try {
            Map<String, BigDecimal> values = objectMapper.readValue(json, new TypeReference<>() { });
            return values == null ? Map.of() : new LinkedHashMap<>(values);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, optionKey + " option is invalid");
        }
    }
}
