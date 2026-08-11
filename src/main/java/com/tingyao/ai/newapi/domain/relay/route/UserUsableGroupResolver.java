package com.tingyao.ai.newapi.domain.relay.route;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.GroupRatioSettingOptionKeys;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/** 解析 Go 用户可用分组及用户组特例。 */
@Service
public class UserUsableGroupResolver {

    private static final String DEFAULT_GROUPS = "{\"default\":\"默认分组\",\"vip\":\"vip分组\"}";

    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final I18nService i18nService;

    public UserUsableGroupResolver(OptionService optionService,
                                   ObjectMapper objectMapper,
                                   I18nService i18nService) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.i18nService = i18nService;
    }

    public Map<String, String> resolve(String userGroup) {
        Map<String, String> usableGroups = readUsableGroups();
        applySpecialUsableGroups(usableGroups, userGroup);
        if (userGroup != null && !userGroup.isBlank()) {
            usableGroups.putIfAbsent(userGroup.trim(), i18nService.translate(I18nMessageKeys.PRICING_USER_GROUP));
        }
        return usableGroups;
    }

    private void applySpecialUsableGroups(Map<String, String> usableGroups, String userGroup) {
        if (userGroup == null || userGroup.isBlank()) {
            return;
        }
        Map<String, String> specialGroups = readSpecialUsableGroups().get(userGroup.trim());
        if (specialGroups == null) {
            return;
        }
        for (Map.Entry<String, String> entry : specialGroups.entrySet()) {
            String groupName = entry.getKey();
            if (groupName.startsWith("-:")) {
                usableGroups.remove(groupName.substring(2));
            } else if (groupName.startsWith("+:")) {
                usableGroups.put(groupName.substring(2), entry.getValue());
            } else {
                usableGroups.put(groupName, entry.getValue());
            }
        }
    }

    private Map<String, String> readUsableGroups() {
        String value = optionService.getValue("UserUsableGroups").orElse(DEFAULT_GROUPS);
        try {
            Map<String, String> groups = objectMapper.readValue(value, new TypeReference<>() { });
            return groups == null ? new LinkedHashMap<>() : new LinkedHashMap<>(groups);
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "UserUsableGroups option is invalid");
        }
    }

    private Map<String, Map<String, String>> readSpecialUsableGroups() {
        String value = optionService.getValue(GroupRatioSettingOptionKeys.GROUP_SPECIAL_USABLE_GROUP).orElse("{}");
        try {
            Map<String, Map<String, String>> groups = objectMapper.readValue(value, new TypeReference<>() { });
            return groups == null ? Map.of() : groups;
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "GroupSpecialUsableGroup option is invalid");
        }
    }
}
