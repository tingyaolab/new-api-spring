package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.stereotype.Component;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
public class TaskAdapterRegistry {
    private final Map<String, TaskAdapter> adapters;
    public TaskAdapterRegistry(List<TaskAdapter> adapters) {
        this.adapters = adapters.stream().collect(Collectors.toUnmodifiableMap(adapter -> adapter.platform().toLowerCase(), Function.identity()));
    }

    public TaskAdapter require(String platform) {
        TaskAdapter adapter = find(platform).orElse(null);
        if (adapter == null) throw new BusinessException(ErrorCode.NOT_IMPLEMENTED, "Task platform is not implemented: " + platform);
        return adapter;
    }

    public Optional<TaskAdapter> find(String platform) {
        return Optional.ofNullable(adapters.get(platform == null ? "" : platform.toLowerCase()));
    }

    public boolean hasAdapters() {
        return !adapters.isEmpty();
    }

    public List<String> supportedPlatforms() {
        return adapters.keySet().stream().sorted().toList();
    }
}
