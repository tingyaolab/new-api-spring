package com.tingyao.ai.newapi.domain.billing.funding;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class BillingPreferenceService {

    private static final Logger LOGGER = LoggerFactory.getLogger(BillingPreferenceService.class);
    private static final String BILLING_PREFERENCE_KEY = "billing_preference";

    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public BillingPreferenceService(UserRepository userRepository, ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    public BillingFundingPreference resolvePreference(Integer userId) {
        if (userId == null) {
            return BillingFundingPreference.SUBSCRIPTION_FIRST;
        }
        return userRepository.findById(userId)
                .map(UserEntity::getSetting)
                .map(this::resolvePreferenceFromSetting)
                .orElse(BillingFundingPreference.SUBSCRIPTION_FIRST);
    }

    public BillingFundingPreference updatePreference(Integer userId, String value) {
        BillingFundingPreference preference = BillingFundingPreference.normalize(value);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "User was not found"));
        ObjectNode settingNode = readSettingObject(user.getSetting());
        settingNode.put(BILLING_PREFERENCE_KEY, preference.getValue());
        try {
            String setting = objectMapper.writeValueAsString(settingNode);
            userRepository.updateSetting(userId, setting);
            return preference;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to serialize user setting");
        }
    }

    private BillingFundingPreference resolvePreferenceFromSetting(String setting) {
        if (setting == null || setting.isBlank()) {
            return BillingFundingPreference.SUBSCRIPTION_FIRST;
        }
        try {
            JsonNode settingNode = objectMapper.readTree(setting);
            JsonNode value = settingNode == null ? null : settingNode.get(BILLING_PREFERENCE_KEY);
            return BillingFundingPreference.normalize(value == null ? null : value.asText());
        } catch (Exception exception) {
            return BillingFundingPreference.SUBSCRIPTION_FIRST;
        }
    }

    private ObjectNode readSettingObject(String setting) {
        if (setting == null || setting.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode settingNode = objectMapper.readTree(setting);
            if (settingNode instanceof ObjectNode objectNode) {
                return objectNode;
            }
        } catch (Exception exception) {
            LOGGER.warn("Failed to parse user setting, resetting malformed setting JSON");
        }
        return objectMapper.createObjectNode();
    }
}
