package com.tingyao.ai.newapi.domain.option;

import com.tingyao.ai.newapi.infrastructure.persistence.option.repository.OptionRepository;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class OptionService {

    private final OptionRepository optionRepository;
    private final OptionDefinitionCatalog optionDefinitionCatalog;
    private final OptionCache optionCache;
    private final Environment environment;

    public OptionService(OptionRepository optionRepository,
                         OptionDefinitionCatalog optionDefinitionCatalog,
                         OptionCache optionCache,
                         Environment environment) {
        this.optionRepository = optionRepository;
        this.optionDefinitionCatalog = optionDefinitionCatalog;
        this.optionCache = optionCache;
        this.environment = environment;
    }

    public OptionSnapshot loadSnapshot() {
        OptionSnapshot snapshot = buildSnapshot(optionRepository.loadSnapshot());
        optionCache.replace(snapshot);
        return snapshot;
    }

    public OptionSnapshot getCurrentSnapshot() {
        return optionCache.getCurrentSnapshot();
    }

    public Optional<String> getValue(String key) {
        return Optional.ofNullable(optionCache.getCurrentSnapshot().get(key));
    }

    public void updateValue(String key, String value) {
        if (!optionRepository.isPersistenceAvailable()) {
            throw new IllegalArgumentException("Option persistence is unavailable in current profile");
        }

        Map<String, String> candidateValues = new LinkedHashMap<>(optionRepository.loadSnapshot());
        candidateValues.put(key, value);
        OptionSnapshot candidateSnapshot = buildSnapshot(candidateValues);
        optionRepository.saveOrUpdate(key, value);
        optionCache.replace(candidateSnapshot);
    }

    public void refresh() {
        loadSnapshot();
    }

    public int getDefinitionCount() {
        return optionDefinitionCatalog.size();
    }

    public List<OptionEntry> listEntries() {
        List<OptionEntry> entries = new ArrayList<>();
        OptionSnapshot snapshot = optionCache.getCurrentSnapshot();

        for (OptionDefinition definition : optionDefinitionCatalog.getDefinitions()) {
            entries.add(buildDefinedEntry(definition, snapshot.get(definition.getKey())));
        }

        for (Map.Entry<String, String> entry : snapshot.getValues().entrySet()) {
            if (optionDefinitionCatalog.contains(entry.getKey())) {
                continue;
            }
            entries.add(new OptionEntry(
                    entry.getKey(),
                    entry.getValue(),
                    false,
                    false,
                    false,
                    false,
                    "Undefined option key"
            ));
        }

        return entries;
    }

    public Optional<OptionEntry> findEntry(String key) {
        OptionSnapshot snapshot = optionCache.getCurrentSnapshot();
        Optional<OptionDefinition> definition = optionDefinitionCatalog.findByKey(key);
        if (definition.isPresent()) {
            return Optional.of(buildDefinedEntry(definition.get(), snapshot.get(key)));
        }
        if (!snapshot.contains(key)) {
            return Optional.empty();
        }
        return Optional.of(new OptionEntry(key, snapshot.get(key), false, false, false, false, "Undefined option key"));
    }

    private OptionSnapshot buildSnapshot(Map<String, String> dbValues) {
        Map<String, String> resolvedValues = new LinkedHashMap<>();

        for (OptionDefinition definition : optionDefinitionCatalog.getDefinitions()) {
            String resolvedValue = resolveValue(definition, dbValues);
            if (resolvedValue == null) {
                if (definition.isRequired()) {
                    throw new OptionValidationException("Missing required option: " + definition.getKey());
                }
                continue;
            }
            validateValue(definition, resolvedValue);
            resolvedValues.put(definition.getKey(), resolvedValue);
        }

        for (Map.Entry<String, String> entry : dbValues.entrySet()) {
            resolvedValues.putIfAbsent(entry.getKey(), entry.getValue());
        }

        return new OptionSnapshot(resolvedValues);
    }

    private String resolveValue(OptionDefinition definition, Map<String, String> dbValues) {
        String environmentValue = readEnvironmentValue(definition);
        if (environmentValue != null) {
            return environmentValue;
        }

        String databaseValue = normalizeValue(dbValues.get(definition.getKey()));
        if (databaseValue != null) {
            return databaseValue;
        }

        return normalizeValue(definition.getDefaultValue());
    }

    private String readEnvironmentValue(OptionDefinition definition) {
        String envKey = definition.getEnvKey();
        if (envKey == null || envKey.isBlank()) {
            return null;
        }
        return normalizeValue(environment.getProperty(envKey));
    }

    private void validateValue(OptionDefinition definition, String value) {
        if (!definition.hasAllowedValues()) {
            return;
        }
        if (definition.getAllowedValues().contains(value)) {
            return;
        }
        throw new OptionValidationException("Invalid option value for "
                + definition.getKey()
                + ", allowed values: "
                + definition.getAllowedValues());
    }

    private String normalizeValue(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }

    private OptionEntry buildDefinedEntry(OptionDefinition definition, String value) {
        return new OptionEntry(
                definition.getKey(),
                value,
                true,
                definition.isRequired(),
                definition.isSensitive(),
                normalizeValue(definition.getDefaultValue()) != null,
                definition.getDescription()
        );
    }
}
