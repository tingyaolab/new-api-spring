package com.tingyao.ai.newapi.domain.relay.route;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 解析 Go AutoGroups 与 UserUsableGroups 的有序交集。 */
@Service
public class AutoGroupResolver {

    private final OptionService optionService;
    private final ObjectMapper objectMapper;
    private final UserUsableGroupResolver userUsableGroupResolver;

    public AutoGroupResolver(OptionService optionService,
                             ObjectMapper objectMapper,
                             UserUsableGroupResolver userUsableGroupResolver) {
        this.optionService = optionService;
        this.objectMapper = objectMapper;
        this.userUsableGroupResolver = userUsableGroupResolver;
    }

    public List<String> resolveForUser(String userGroup) {
        List<String> configuredGroups = readAutoGroups();
        Map<String, String> usableGroups = userUsableGroupResolver.resolve(userGroup);
        List<String> result = new ArrayList<>();
        for (String group : configuredGroups) {
            if (usableGroups.containsKey(group)) {
                result.add(group);
            }
        }
        return result;
    }

    private List<String> readAutoGroups() {
        String value = optionService.getValue("AutoGroups").orElse("[\"default\"]");
        try {
            List<String> groups = objectMapper.readValue(value, new TypeReference<>() {});
            if (groups == null) {
                return List.of();
            }
            return groups.stream().filter(group -> group != null && !group.isBlank()).map(String::trim).toList();
        } catch (Exception exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "AutoGroups option is invalid");
        }
    }

}
