package com.tingyao.ai.newapi.domain.model.matching;

import org.springframework.stereotype.Component;

/** 将带运行参数的模型名归并为 Go 配置匹配键。 */
@Component
public class ModelNameMatchingNormalizer {

    /** 保持规则顺序与 Go FormatMatchingModelName 一致。 */
    public String normalize(String modelName) {
        if (modelName == null) {
            return null;
        }
        if (modelName.startsWith("gemini-2.5-flash-lite") && modelName.contains("-thinking-")) {
            return "gemini-2.5-flash-lite-thinking-*";
        }
        if (modelName.startsWith("gemini-2.5-flash") && modelName.contains("-thinking-")) {
            return "gemini-2.5-flash-thinking-*";
        }
        if (modelName.startsWith("gemini-2.5-pro") && modelName.contains("-thinking-")) {
            return "gemini-2.5-pro-thinking-*";
        }
        if (modelName.startsWith("gpt-4-gizmo")) {
            return "gpt-4-gizmo-*";
        }
        if (modelName.startsWith("gpt-4o-gizmo")) {
            return "gpt-4o-gizmo-*";
        }
        return modelName;
    }
}
