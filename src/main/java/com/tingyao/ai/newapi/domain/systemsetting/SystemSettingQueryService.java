package com.tingyao.ai.newapi.domain.systemsetting;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionEntry;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SystemSettingQueryService {

    private final OptionService optionService;

    public SystemSettingQueryService(OptionService optionService) {
        this.optionService = optionService;
    }

    public List<OptionEntry> listOptions() {
        return optionService.listEntries();
    }

    public OptionEntry getOption(String key) {
        return optionService.findEntry(key)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ARGUMENT, "Option not found"));
    }

    public int getDefinitionCount() {
        return optionService.getDefinitionCount();
    }

    public int getSnapshotSize() {
        return optionService.getCurrentSnapshot().getValues().size();
    }
}
