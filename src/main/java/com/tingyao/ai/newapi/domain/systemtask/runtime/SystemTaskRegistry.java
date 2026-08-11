package com.tingyao.ai.newapi.domain.systemtask.runtime;

import com.tingyao.ai.newapi.domain.systemtask.model.SystemTask;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
@Service
public class SystemTaskRegistry {

    private final Map<String, SystemTaskHandler> handlers = new LinkedHashMap<>();

    public SystemTaskRegistry(List<SystemTaskHandler> discoveredHandlers) {
        List<SystemTaskHandler> sortedHandlers = new ArrayList<>(discoveredHandlers);
        sortedHandlers.sort(Comparator.comparing(SystemTaskHandler::type));
        for (SystemTaskHandler handler : sortedHandlers) {
            if (handler != null && handler.type() != null && !handler.type().isBlank()) {
                handlers.put(handler.type(), handler);
            }
        }
    }

    public List<SystemTaskHandler> listHandlers() {
        return List.copyOf(handlers.values());
    }

    public List<ScheduledSystemTaskHandler> listScheduledHandlers() {
        List<ScheduledSystemTaskHandler> scheduledHandlers = new ArrayList<>();
        for (SystemTaskHandler handler : handlers.values()) {
            if (handler instanceof ScheduledSystemTaskHandler scheduledHandler) {
                scheduledHandlers.add(scheduledHandler);
            }
        }
        return scheduledHandlers;
    }
}
