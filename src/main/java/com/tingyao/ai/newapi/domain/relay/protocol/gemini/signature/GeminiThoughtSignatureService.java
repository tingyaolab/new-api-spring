package com.tingyao.ai.newapi.domain.relay.protocol.gemini.signature;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.domain.relay.protocol.gemini.GeminiSettingsResolver;
import org.springframework.stereotype.Component;

/** 为模型思考后的函数调用与内容补充兼容签名。 */
@Component
public class GeminiThoughtSignatureService {

    /** Go 使用的兼容签名，允许无原始签名的历史上下文继续调用。 */
    private static final String BYPASS_SIGNATURE = "context_engineering_is_the_way_to_go";

    private final GeminiSettingsResolver settingsResolver;

    public GeminiThoughtSignatureService(GeminiSettingsResolver settingsResolver) {
        this.settingsResolver = settingsResolver;
    }

    public boolean isEnabled() {
        return settingsResolver.isFunctionCallThoughtSignatureEnabled();
    }

    public void attach(ObjectNode part) {
        if (isEnabled() && part != null) {
            part.put("thoughtSignature", BYPASS_SIGNATURE);
        }
    }
}
