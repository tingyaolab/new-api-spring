package com.tingyao.ai.newapi.domain.channel.upstream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.domain.channel.ChannelAbilityService;
import com.tingyao.ai.newapi.domain.channel.ChannelCacheRefreshService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
public class ChannelUpstreamModelUpdateService {

    private static final String CHECK_ENABLED = "upstream_model_update_check_enabled";
    private static final String AUTO_SYNC_ENABLED = "upstream_model_update_auto_sync_enabled";
    private static final String LAST_CHECK_TIME = "upstream_model_update_last_check_time";
    private static final String LAST_DETECTED_MODELS = "upstream_model_update_last_detected_models";
    private static final String LAST_REMOVED_MODELS = "upstream_model_update_last_removed_models";
    private static final String IGNORED_MODELS = "upstream_model_update_ignored_models";

    private final ChannelRepository channelRepository;
    private final ChannelUpstreamModelClient upstreamModelClient;
    private final ChannelAbilityService channelAbilityService;
    private final ChannelCacheRefreshService channelCacheRefreshService;
    private final NewApiProperties newApiProperties;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ChannelUpstreamModelUpdateService(ChannelRepository channelRepository,
                                             ChannelUpstreamModelClient upstreamModelClient,
                                             ChannelAbilityService channelAbilityService,
                                             ChannelCacheRefreshService channelCacheRefreshService,
                                             NewApiProperties newApiProperties,
                                             ObjectMapper objectMapper,
                                             Clock clock) {
        this.channelRepository = channelRepository;
        this.upstreamModelClient = upstreamModelClient;
        this.channelAbilityService = channelAbilityService;
        this.channelCacheRefreshService = channelCacheRefreshService;
        this.newApiProperties = newApiProperties;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public boolean isCheckEnabled(ChannelEntity channel) {
        return readSettings(channel).settings().isCheckEnabled();
    }

    public ChannelUpstreamModelUpdateResult checkAndPersist(ChannelEntity channel,
                                                            boolean force,
                                                            boolean allowAutoApply) {
        ParsedSettings parsedSettings = readSettings(channel);
        ChannelUpstreamModelSettings settings = parsedSettings.settings();
        long now = clock.instant().getEpochSecond();
        if (!force && settings.getLastCheckTime() > 0) {
            long elapsedSeconds = now - settings.getLastCheckTime();
            if (elapsedSeconds < minCheckIntervalSeconds()) {
                return new ChannelUpstreamModelUpdateResult(
                        channel,
                        List.of(),
                        List.of(),
                        false,
                        0,
                        true,
                        settings.getLastCheckTime());
            }
        }

        List<String> upstreamModels;
        settings.setLastCheckTime(now);
        try {
            upstreamModels = upstreamModelClient.fetchModelIds(channel);
        } catch (RuntimeException exception) {
            persistSettings(channel, parsedSettings.root(), settings, false);
            throw exception;
        }

        ChannelUpstreamModelChange change = collectPendingChanges(
                parseCsv(channel.getModels()),
                upstreamModels,
                settings.getIgnoredModels(),
                parseModelMapping(channel.getModelMapping()));

        boolean modelsChanged = false;
        int autoAddedModels = 0;
        List<String> pendingAddModels = change.getAddModels();
        if (allowAutoApply && settings.isAutoSyncEnabled() && !pendingAddModels.isEmpty()) {
            List<String> mergedModels = mergeModelNames(parseCsv(channel.getModels()), pendingAddModels);
            autoAddedModels = Math.max(0, mergedModels.size() - parseCsv(channel.getModels()).size());
            if (autoAddedModels > 0) {
                channel.setModels(String.join(",", mergedModels));
                modelsChanged = true;
            }
            settings.setLastDetectedModels(List.of());
        } else {
            settings.setLastDetectedModels(pendingAddModels);
        }
        settings.setLastRemovedModels(change.getRemoveModels());

        persistSettings(channel, parsedSettings.root(), settings, modelsChanged);
        if (modelsChanged) {
            channelAbilityService.rebuildChannelAbilities(channel);
            channelCacheRefreshService.refresh();
        }
        return new ChannelUpstreamModelUpdateResult(
                channel,
                settings.getLastDetectedModels(),
                settings.getLastRemovedModels(),
                modelsChanged,
                autoAddedModels,
                false,
                settings.getLastCheckTime());
    }

    public ChannelUpstreamModelApplyResult applyChannelChanges(ChannelEntity channel,
                                                               List<String> addModelsInput,
                                                               List<String> ignoreModelsInput,
                                                               List<String> removeModelsInput) {
        return applyChannelChanges(channel, addModelsInput, ignoreModelsInput, removeModelsInput, true);
    }

    public ChannelUpstreamModelApplyAllResult applyAllPendingChanges(List<ChannelEntity> channels) {
        List<ChannelUpstreamModelApplyResult> results = new ArrayList<>();
        List<Integer> failedChannelIds = new ArrayList<>();
        boolean refreshNeeded = false;
        int addedModelCount = 0;
        int removedModelCount = 0;
        if (channels == null) {
            return new ChannelUpstreamModelApplyAllResult(0, 0, 0, List.of(), List.of());
        }

        for (ChannelEntity channel : channels) {
            if (channel == null || !isCheckEnabled(channel)) {
                continue;
            }
            ParsedSettings parsedSettings = readSettings(channel);
            List<String> pendingAddModels = parsedSettings.settings().getLastDetectedModels();
            List<String> pendingRemoveModels = parsedSettings.settings().getLastRemovedModels();
            if (pendingAddModels.isEmpty() && pendingRemoveModels.isEmpty()) {
                continue;
            }
            try {
                ChannelUpstreamModelApplyResult result = applyChannelChanges(
                        channel,
                        pendingAddModels,
                        null,
                        pendingRemoveModels,
                        false);
                refreshNeeded = refreshNeeded || result.isModelsChanged();
                addedModelCount += result.getAddedModels().size();
                removedModelCount += result.getRemovedModels().size();
                results.add(result);
            } catch (RuntimeException exception) {
                failedChannelIds.add(channel.getId());
            }
        }
        if (refreshNeeded) {
            channelCacheRefreshService.refresh();
        }
        return new ChannelUpstreamModelApplyAllResult(
                results.size(),
                addedModelCount,
                removedModelCount,
                failedChannelIds,
                results);
    }

    private ChannelUpstreamModelApplyResult applyChannelChanges(ChannelEntity channel,
                                                                List<String> addModelsInput,
                                                                List<String> ignoreModelsInput,
                                                                List<String> removeModelsInput,
                                                                boolean refreshOnChange) {
        ParsedSettings parsedSettings = readSettings(channel);
        ChannelUpstreamModelSettings settings = parsedSettings.settings();
        List<String> pendingAddModels = settings.getLastDetectedModels();
        List<String> pendingRemoveModels = settings.getLastRemovedModels();

        List<String> addModels = intersectModelNames(addModelsInput, pendingAddModels);
        List<String> ignoreModels = intersectModelNames(ignoreModelsInput, pendingAddModels);
        List<String> removeModels = intersectModelNames(removeModelsInput, pendingRemoveModels);
        removeModels = subtractModelNames(removeModels, addModels);

        List<String> originModels = parseCsv(channel.getModels());
        List<String> nextModels = applySelectedModelChanges(originModels, addModels, removeModels);
        boolean modelsChanged = !originModels.equals(nextModels);
        if (modelsChanged) {
            channel.setModels(String.join(",", nextModels));
        }

        List<String> nextIgnoredModels = mergeModelNames(settings.getIgnoredModels(), ignoreModels);
        if (!addModels.isEmpty()) {
            nextIgnoredModels = subtractModelNames(nextIgnoredModels, addModels);
        }
        List<String> remainingModels = subtractModelNames(pendingAddModels, mergeModelNames(addModels, ignoreModels));
        List<String> remainingRemoveModels = subtractModelNames(pendingRemoveModels, removeModels);
        settings.setIgnoredModels(nextIgnoredModels);
        settings.setLastDetectedModels(remainingModels);
        settings.setLastRemovedModels(remainingRemoveModels);
        settings.setLastCheckTime(clock.instant().getEpochSecond());

        writeSettings(parsedSettings.root(), settings);
        persistSettings(channel, parsedSettings.root(), settings, modelsChanged);
        if (modelsChanged) {
            channelAbilityService.rebuildChannelAbilities(channel);
            if (refreshOnChange) {
                channelCacheRefreshService.refresh();
            }
        }
        return new ChannelUpstreamModelApplyResult(
                channel,
                addModels,
                removeModels,
                ignoreModels,
                remainingModels,
                remainingRemoveModels,
                modelsChanged,
                parsedSettings.root().deepCopy());
    }

    ChannelUpstreamModelChange collectPendingChanges(List<String> localModels,
                                                     List<String> upstreamModels,
                                                     List<String> ignoredModels,
                                                     Map<String, String> modelMapping) {
        List<String> normalizedLocalModels = normalizeModelNames(localModels);
        List<String> normalizedUpstreamModels = normalizeModelNames(upstreamModels);

        Set<String> localSet = new LinkedHashSet<>(normalizedLocalModels);
        Set<String> upstreamSet = new LinkedHashSet<>(normalizedUpstreamModels);
        Set<String> redirectSourceSet = new LinkedHashSet<>();
        Set<String> redirectTargetSet = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : modelMapping.entrySet()) {
            redirectSourceSet.add(entry.getKey());
            redirectTargetSet.add(entry.getValue());
        }

        Set<String> coveredUpstreamSet = new LinkedHashSet<>(localSet);
        coveredUpstreamSet.addAll(redirectTargetSet);

        List<String> pendingAddModels = new ArrayList<>();
        for (String modelName : normalizedUpstreamModels) {
            if (coveredUpstreamSet.contains(modelName) || isIgnored(modelName, ignoredModels)) {
                continue;
            }
            pendingAddModels.add(modelName);
        }

        List<String> pendingRemoveModels = new ArrayList<>();
        for (String modelName : normalizedLocalModels) {
            if (redirectSourceSet.contains(modelName)) {
                continue;
            }
            if (!upstreamSet.contains(modelName)) {
                pendingRemoveModels.add(modelName);
            }
        }
        return new ChannelUpstreamModelChange(pendingAddModels, pendingRemoveModels);
    }

    private ParsedSettings readSettings(ChannelEntity channel) {
        ObjectNode root = readSettingsRoot(channel == null ? null : channel.getSettings());
        ChannelUpstreamModelSettings settings = new ChannelUpstreamModelSettings();
        settings.setCheckEnabled(root.path(CHECK_ENABLED).asBoolean(false));
        settings.setAutoSyncEnabled(root.path(AUTO_SYNC_ENABLED).asBoolean(false));
        settings.setLastCheckTime(root.path(LAST_CHECK_TIME).asLong(0L));
        settings.setLastDetectedModels(readTextArray(root.get(LAST_DETECTED_MODELS)));
        settings.setLastRemovedModels(readTextArray(root.get(LAST_REMOVED_MODELS)));
        settings.setIgnoredModels(readTextArray(root.get(IGNORED_MODELS)));
        return new ParsedSettings(root, settings);
    }

    private ObjectNode readSettingsRoot(String settingsJson) {
        if (settingsJson == null || settingsJson.isBlank()) {
            return objectMapper.createObjectNode();
        }
        try {
            JsonNode root = objectMapper.readTree(settingsJson);
            if (root != null && root.isObject()) {
                return (ObjectNode) root;
            }
        } catch (Exception ignored) {
            return objectMapper.createObjectNode();
        }
        return objectMapper.createObjectNode();
    }

    private void persistSettings(ChannelEntity channel,
                                 ObjectNode root,
                                 ChannelUpstreamModelSettings settings,
                                 boolean updateModels) {
        writeSettings(root, settings);
        String nextSettings = root.toString();
        channel.setSettings(nextSettings);
        String models = updateModels ? channel.getModels() : null;
        channelRepository.updateUpstreamModelSettings(channel.getId(), nextSettings, models);
    }

    private void writeSettings(ObjectNode root, ChannelUpstreamModelSettings settings) {
        root.put(CHECK_ENABLED, settings.isCheckEnabled());
        root.put(AUTO_SYNC_ENABLED, settings.isAutoSyncEnabled());
        root.put(LAST_CHECK_TIME, settings.getLastCheckTime());
        writeTextArray(root, LAST_DETECTED_MODELS, settings.getLastDetectedModels());
        writeTextArray(root, LAST_REMOVED_MODELS, settings.getLastRemovedModels());
        writeTextArray(root, IGNORED_MODELS, settings.getIgnoredModels());
    }

    private void writeTextArray(ObjectNode root, String fieldName, List<String> values) {
        ArrayNode arrayNode = root.putArray(fieldName);
        for (String value : normalizeModelNames(values)) {
            arrayNode.add(value);
        }
    }

    private List<String> readTextArray(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (JsonNode item : node) {
            if (item != null && item.isTextual()) {
                values.add(item.asText());
            }
        }
        return normalizeModelNames(values);
    }

    private List<String> parseCsv(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return normalizeModelNames(List.of(value.split(",")));
    }

    private List<String> normalizeModelNames(List<String> models) {
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (models == null) {
            return List.of();
        }
        for (String model : models) {
            if (model == null) {
                continue;
            }
            String trimmedModel = model.trim();
            if (!trimmedModel.isEmpty()) {
                normalized.add(trimmedModel);
            }
        }
        return new ArrayList<>(normalized);
    }

    private List<String> mergeModelNames(List<String> base, List<String> appended) {
        List<String> merged = normalizeModelNames(base);
        Set<String> seen = new LinkedHashSet<>(merged);
        for (String model : normalizeModelNames(appended)) {
            if (seen.add(model)) {
                merged.add(model);
            }
        }
        return merged;
    }

    private List<String> subtractModelNames(List<String> base, List<String> removed) {
        Set<String> removeSet = new LinkedHashSet<>(normalizeModelNames(removed));
        List<String> result = new ArrayList<>();
        for (String model : normalizeModelNames(base)) {
            if (!removeSet.contains(model)) {
                result.add(model);
            }
        }
        return result;
    }

    private List<String> intersectModelNames(List<String> base, List<String> allowed) {
        Set<String> allowedSet = new LinkedHashSet<>(normalizeModelNames(allowed));
        List<String> result = new ArrayList<>();
        for (String model : normalizeModelNames(base)) {
            if (allowedSet.contains(model)) {
                result.add(model);
            }
        }
        return result;
    }

    private List<String> applySelectedModelChanges(List<String> originModels,
                                                   List<String> addModels,
                                                   List<String> removeModels) {
        List<String> normalizedAddModels = normalizeModelNames(addModels);
        List<String> normalizedRemoveModels = subtractModelNames(normalizeModelNames(removeModels), normalizedAddModels);
        return subtractModelNames(mergeModelNames(originModels, normalizedAddModels), normalizedRemoveModels);
    }

    private boolean isIgnored(String modelName, List<String> ignoredModels) {
        for (String ignoredModel : normalizeModelNames(ignoredModels)) {
            if (ignoredModel.startsWith("regex:")) {
                String regex = ignoredModel.substring("regex:".length()).trim();
                try {
                    if (!regex.isBlank() && Pattern.matches(regex, modelName)) {
                        return true;
                    }
                } catch (PatternSyntaxException ignored) {
                    continue;
                }
            }
            if (ignoredModel.equals(modelName)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, String> parseModelMapping(String modelMappingJson) {
        if (modelMappingJson == null || modelMappingJson.isBlank() || "{}".equals(modelMappingJson.trim())) {
            return Map.of();
        }
        try {
            JsonNode root = objectMapper.readTree(modelMappingJson);
            if (root == null || !root.isObject()) {
                return Map.of();
            }
            Map<String, String> mapping = new LinkedHashMap<>();
            root.fields().forEachRemaining(entry -> {
                String source = entry.getKey() == null ? "" : entry.getKey().trim();
                JsonNode value = entry.getValue();
                String target = value == null || !value.isTextual() ? "" : value.asText().trim();
                if (!source.isEmpty() && !target.isEmpty()) {
                    mapping.put(source, target);
                }
            });
            return mapping;
        } catch (Exception exception) {
            return Map.of();
        }
    }

    private long minCheckIntervalSeconds() {
        return Math.max(0, newApiProperties.getSystemTask().getModelUpdateMinCheckIntervalSeconds());
    }

    private static class ParsedSettings {

        private final ObjectNode root;
        private final ChannelUpstreamModelSettings settings;

        private ParsedSettings(ObjectNode root, ChannelUpstreamModelSettings settings) {
            this.root = root;
            this.settings = settings;
        }

        private ObjectNode root() {
            return root;
        }

        private ChannelUpstreamModelSettings settings() {
            return settings;
        }
    }
}
