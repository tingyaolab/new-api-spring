package com.tingyao.ai.newapi.domain.relay.query;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 按令牌、计费配置和用户偏好筛选模型列表。 */
@Service
public class ModelListVisibilityService {

    private static final String SELF_USE_MODE_ENABLED = "SelfUseModeEnabled";
    private static final String ACCEPT_UNSET_RATIO_MODEL = "accept_unset_model_ratio_model";

    private final BillingRatioService billingRatioService;
    private final OptionService optionService;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public ModelListVisibilityService(BillingRatioService billingRatioService,
                                      OptionService optionService,
                                      UserRepository userRepository,
                                      ObjectMapper objectMapper) {
        this.billingRatioService = billingRatioService;
        this.optionService = optionService;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    public List<String> filterVisibleModels(TokenContext tokenContext, List<String> groupModelNames) {
        // 白名单分支不查询渠道能力，保持 Go 的直接枚举语义。
        List<String> candidateModels = tokenContext.isModelLimitsEnabled()
                ? readTokenModelLimits(tokenContext.getModelLimits())
                : List.copyOf(groupModelNames);
        if (acceptsUnsetRatioModel(tokenContext.getUserId())) {
            return candidateModels;
        }
        List<String> visibleModels = new ArrayList<>();
        for (String candidateModel : candidateModels) {
            if (billingRatioService.hasModelBillingConfig(candidateModel)) {
                visibleModels.add(candidateModel);
            }
        }
        return visibleModels;
    }

    private List<String> readTokenModelLimits(String modelLimits) {
        if (modelLimits == null || modelLimits.isEmpty()) {
            return List.of();
        }
        // Go 使用 map 保存白名单；此处保留首次出现顺序以确保响应稳定。
        Set<String> uniqueModels = new LinkedHashSet<>();
        for (String modelName : modelLimits.split(",", -1)) {
            uniqueModels.add(modelName);
        }
        return new ArrayList<>(uniqueModels);
    }

    private boolean acceptsUnsetRatioModel(Integer userId) {
        // 运营自用模式优先于用户个人偏好。
        if (Boolean.parseBoolean(optionService.getValue(SELF_USE_MODE_ENABLED).orElse("false"))) {
            return true;
        }
        if (userId == null || userId <= 0 || !userRepository.isPersistenceAvailable()) {
            return false;
        }
        return userRepository.findById(userId)
                .map(UserEntity::getSetting)
                .map(this::readAcceptUnsetRatioModel)
                .orElse(false);
    }

    private boolean readAcceptUnsetRatioModel(String setting) {
        if (setting == null || setting.isBlank()) {
            return false;
        }
        try {
            JsonNode settingNode = objectMapper.readTree(setting);
            JsonNode acceptUnsetRatioNode = settingNode.path(ACCEPT_UNSET_RATIO_MODEL);
            return acceptUnsetRatioNode.isBoolean() && acceptUnsetRatioNode.booleanValue();
        } catch (Exception exception) {
            // Go 忽略用户设置读取失败，本处按未开启偏好继续筛选。
            return false;
        }
    }
}
