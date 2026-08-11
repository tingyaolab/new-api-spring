package com.tingyao.ai.newapi.domain.token.access;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.model.matching.ModelNameMatchingNormalizer;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.util.Map;

/** 统一校验 API Key token 的模型访问范围。 */
@Service
public class TokenModelAccessService {

    private final ModelNameMatchingNormalizer modelNameMatchingNormalizer;

    public TokenModelAccessService(ModelNameMatchingNormalizer modelNameMatchingNormalizer) {
        this.modelNameMatchingNormalizer = modelNameMatchingNormalizer;
    }

    /** 仅规范化请求模型，白名单键保持管理员配置原值。 */
    public void validateAllowedModel(TokenContext tokenContext, String requestModel) {
        // Go 对管理员 Token 的指定渠道后缀先直达渠道，不进入模型白名单校验。
        if (tokenContext.getSpecificChannelId() != null) {
            return;
        }
        if (!tokenContext.isModelLimitsEnabled()) {
            return;
        }
        String modelLimits = tokenContext.getModelLimits();
        if (modelLimits == null || modelLimits.isBlank()) {
            throw new I18nBusinessException(
                    ErrorCode.FORBIDDEN, I18nMessageKeys.DISTRIBUTOR_TOKEN_NO_MODEL_ACCESS);
        }
        String matchingModel = modelNameMatchingNormalizer.normalize(requestModel);
        for (String configuredModel : modelLimits.split(",")) {
            if (matchingModel.equals(configuredModel.trim())) {
                return;
            }
        }
        throw new I18nBusinessException(
                ErrorCode.FORBIDDEN,
                I18nMessageKeys.DISTRIBUTOR_TOKEN_MODEL_FORBIDDEN,
                Map.of("Model", requestModel)
        );
    }
}
