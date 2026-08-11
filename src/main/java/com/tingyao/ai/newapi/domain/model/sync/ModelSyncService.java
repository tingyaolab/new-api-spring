package com.tingyao.ai.newapi.domain.model.sync;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.model.MissingModelQueryService;
import com.tingyao.ai.newapi.domain.model.PricingMetadataService;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.VendorEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.model.sync.ModelSyncOverwriteRequest;
import com.tingyao.ai.newapi.web.dto.model.sync.ModelSyncRequest;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 拉取官方模型元数据，提供差异预览和经确认后的字段同步。 */
@Service
public class ModelSyncService {

    private static final Logger log = LoggerFactory.getLogger(ModelSyncService.class);
    private static final String DEFAULT_UPSTREAM_BASE = "https://basellm.github.io/llm-metadata";
    private static final int MAX_RESPONSE_BYTES = 10 * 1024 * 1024;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(15);
    private static final int RETRY_TIMES = 3;
    private static final int STATUS_ENABLED = 1;
    private static final int NAME_RULE_EXACT = 0;
    private static final Set<String> OVERWRITABLE_FIELDS = Set.of(
            "description", "icon", "tags", "vendor", "name_rule", "status");

    private final MissingModelQueryService missingModelQueryService;
    private final ModelRepository modelRepository;
    private final VendorRepository vendorRepository;
    private final PricingMetadataService pricingMetadataService;
    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final ModelSyncExecutor modelSyncExecutor;
    private final ObjectMapper objectMapper;
    private final Map<String, CachedUpstreamBody> responseCache = new HashMap<>();

    public ModelSyncService(MissingModelQueryService missingModelQueryService,
                            ModelRepository modelRepository,
                            VendorRepository vendorRepository,
                            PricingMetadataService pricingMetadataService,
                            SsrfProtectedRemoteContentClient remoteContentClient,
                            ModelSyncExecutor modelSyncExecutor,
                            ObjectMapper objectMapper) {
        this.missingModelQueryService = missingModelQueryService;
        this.modelRepository = modelRepository;
        this.vendorRepository = vendorRepository;
        this.pricingMetadataService = pricingMetadataService;
        this.remoteContentClient = remoteContentClient;
        this.modelSyncExecutor = modelSyncExecutor;
        this.objectMapper = objectMapper;
    }

    public ModelSyncPreviewResult preview(String locale, String source) {
        UpstreamData upstreamData = loadUpstreamData(locale);
        Map<String, UpstreamModel> upstreamByName = mapModels(upstreamData.getModels());
        Map<Integer, String> vendorNames = loadVendorNames();
        List<ModelSyncConflict> conflicts = findConflicts(upstreamByName, vendorNames);
        List<String> missing = findSyncableMissingModels(upstreamByName);
        return new ModelSyncPreviewResult(missing, conflicts, upstreamData.getSource());
    }

    @Transactional
    public ModelSyncResult sync(ModelSyncRequest request) {
        ensurePersistenceAvailable();
        List<String> missingModels = missingModelQueryService.listMissingModels();
        List<ModelSyncOverwriteRequest> overwriteRequests = normalizeOverwriteRequests(request);
        ModelSyncSource source = resolveSource(request == null ? null : request.getLocale());
        if (missingModels.isEmpty() && overwriteRequests.isEmpty()) {
            return emptyResult(source);
        }

        UpstreamData upstreamData = loadUpstreamData(request == null ? null : request.getLocale());
        Map<String, UpstreamModel> upstreamByName = mapModels(upstreamData.getModels());
        Map<String, UpstreamVendor> vendorsByName = mapVendors(upstreamData.getVendors());
        SyncCounters counters = new SyncCounters();
        Map<String, Integer> vendorIds = new HashMap<>();

        createMissingModels(missingModels, upstreamByName, vendorsByName, vendorIds, counters);
        overwriteExistingModels(overwriteRequests, upstreamByName, vendorsByName, vendorIds, counters);
        if (counters.hasModelChanges()) {
            pricingMetadataService.refreshPricing();
        }
        return counters.toResult(upstreamData.getSource());
    }

    private UpstreamData loadUpstreamData(String locale) {
        ModelSyncSource source = resolveSource(locale);
        Future<List<UpstreamVendor>> vendorsFuture = modelSyncExecutor.getExecutor()
                .submit(() -> fetchVendors(source.getVendorsUrl()));
        Future<List<UpstreamModel>> modelsFuture = modelSyncExecutor.getExecutor()
                .submit(() -> fetchModels(source.getModelsUrl()));
        List<UpstreamModel> models = getRequiredModels(modelsFuture);
        List<UpstreamVendor> vendors = getOptionalVendors(vendorsFuture);
        return new UpstreamData(models, vendors, source);
    }

    private List<UpstreamModel> getRequiredModels(Future<List<UpstreamModel>> future) {
        try {
            return future.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw upstreamFetchFailed(exception);
        } catch (ExecutionException exception) {
            throw upstreamFetchFailed(exception.getCause());
        }
    }

    private List<UpstreamVendor> getOptionalVendors(Future<List<UpstreamVendor>> future) {
        try {
            return future.get();
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            log.warn("Upstream vendor fetch interrupted");
            return List.of();
        } catch (ExecutionException exception) {
            log.warn("Upstream vendor fetch failed, reason={}", safeError(exception.getCause()));
            return List.of();
        }
    }

    private List<UpstreamModel> fetchModels(String url) throws IOException {
        JsonNode data = fetchData(url);
        List<UpstreamModel> result = new ArrayList<>();
        for (JsonNode item : data) {
            String modelName = text(item, "model_name");
            if (!modelName.isEmpty()) {
                result.add(new UpstreamModel(modelName, text(item, "description"), text(item, "icon"),
                        text(item, "tags"), text(item, "vendor_name"), integer(item, "name_rule"),
                        integer(item, "status")));
            }
        }
        return result;
    }

    private List<UpstreamVendor> fetchVendors(String url) throws IOException {
        JsonNode data = fetchData(url);
        List<UpstreamVendor> result = new ArrayList<>();
        for (JsonNode item : data) {
            String name = text(item, "name");
            if (!name.isEmpty()) {
                result.add(new UpstreamVendor(name, text(item, "description"), text(item, "icon"),
                        integer(item, "status")));
            }
        }
        return result;
    }

    private JsonNode fetchData(String url) throws IOException {
        byte[] body = requestWithRetry(url);
        JsonNode root = objectMapper.readTree(body);
        if (root == null) {
            throw new IOException("Upstream response is empty");
        }
        if (root.isArray()) {
            return root;
        }
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            throw new IOException("Upstream response data is invalid");
        }
        return data;
    }

    private byte[] requestWithRetry(String url) throws IOException {
        IOException lastFailure = null;
        for (int attempt = 0; attempt < RETRY_TIMES; attempt++) {
            try {
                return requestOnce(url);
            } catch (IOException exception) {
                lastFailure = exception;
                if (attempt + 1 < RETRY_TIMES) {
                    pauseRetry(attempt);
                }
            }
        }
        throw lastFailure == null ? new IOException("Upstream request failed") : lastFailure;
    }

    private byte[] requestOnce(String url) throws IOException {
        Map<String, String> headers = new LinkedHashMap<>();
        synchronized (responseCache) {
            CachedUpstreamBody cached = responseCache.get(url);
            if (cached != null && cached.getEtag() != null) {
                headers.put("If-None-Match", cached.getEtag());
            }
        }
        try (RemoteContentResponse response = remoteContentClient.get(url, headers, REQUEST_TIMEOUT)) {
            if (response.getStatusCode() == 304) {
                synchronized (responseCache) {
                    CachedUpstreamBody cached = responseCache.get(url);
                    if (cached != null) {
                        return cached.getBody();
                    }
                }
                throw new IOException("ETag cache is missing for 304 response");
            }
            if (response.getStatusCode() != 200) {
                throw new IOException("Upstream returned HTTP " + response.getStatusCode());
            }
            byte[] body = readLimited(response.getBody());
            synchronized (responseCache) {
                responseCache.put(url, new CachedUpstreamBody(response.getHeaderValue("ETag"), body));
            }
            return body;
        }
    }

    private byte[] readLimited(InputStream inputStream) throws IOException {
        byte[] buffer = new byte[8192];
        int total = 0;
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            total += read;
            if (total > MAX_RESPONSE_BYTES) {
                throw new IOException("Upstream response exceeds 10 MiB");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private void createMissingModels(List<String> missingModels, Map<String, UpstreamModel> upstreamByName,
                                     Map<String, UpstreamVendor> vendorsByName, Map<String, Integer> vendorIds,
                                     SyncCounters counters) {
        for (String modelName : missingModels) {
            UpstreamModel upstream = upstreamByName.get(modelName);
            if (upstream == null) {
                counters.skippedModels.add(modelName);
                continue;
            }
            ModelEntity existing = modelRepository.findByModelName(modelName).orElse(null);
            if (existing != null) {
                if (isSyncDisabled(existing)) {
                    counters.skippedModels.add(modelName);
                }
                continue;
            }
            ModelEntity entity = new ModelEntity();
            entity.setModelName(modelName);
            applyUpstreamValues(entity, upstream, vendorsByName, vendorIds, counters, OVERWRITABLE_FIELDS);
            entity.setSyncOfficial(STATUS_ENABLED);
            entity.setCreatedTime(Instant.now().getEpochSecond());
            entity.setUpdatedTime(Instant.now().getEpochSecond());
            modelRepository.insert(entity);
            counters.createdModels++;
            counters.createdList.add(modelName);
        }
    }

    private void overwriteExistingModels(List<ModelSyncOverwriteRequest> requests,
                                         Map<String, UpstreamModel> upstreamByName,
                                         Map<String, UpstreamVendor> vendorsByName,
                                         Map<String, Integer> vendorIds, SyncCounters counters) {
        for (ModelSyncOverwriteRequest request : requests) {
            UpstreamModel upstream = upstreamByName.get(request.getModelName());
            ModelEntity local = modelRepository.findByModelName(request.getModelName()).orElse(null);
            if (upstream == null || local == null || isSyncDisabled(local)) {
                continue;
            }
            Set<String> fields = acceptedFields(request.getFields());
            if (fields.isEmpty()) {
                continue;
            }
            applyUpstreamValues(local, upstream, vendorsByName, vendorIds, counters, fields);
            local.setUpdatedTime(Instant.now().getEpochSecond());
            modelRepository.update(local);
            counters.updatedModels++;
            counters.updatedList.add(local.getModelName());
        }
    }

    private void applyUpstreamValues(ModelEntity entity, UpstreamModel upstream,
                                     Map<String, UpstreamVendor> vendorsByName, Map<String, Integer> vendorIds,
                                     SyncCounters counters, Set<String> fields) {
        if (fields.contains("description")) entity.setDescription(upstream.getDescription());
        if (fields.contains("icon")) entity.setIcon(upstream.getIcon());
        if (fields.contains("tags")) entity.setTags(upstream.getTags());
        if (fields.contains("vendor")) {
            entity.setVendorId(ensureVendor(upstream.getVendorName(), vendorsByName, vendorIds, counters));
        }
        if (fields.contains("name_rule")) entity.setNameRule(defaultValue(upstream.getNameRule(), NAME_RULE_EXACT));
        if (fields.contains("status")) {
            entity.setStatus(chooseStatus(upstream.getStatus(), defaultValue(entity.getStatus(), STATUS_ENABLED)));
        }
    }

    private Integer ensureVendor(String vendorName, Map<String, UpstreamVendor> vendorsByName,
                                 Map<String, Integer> vendorIds, SyncCounters counters) {
        String normalizedName = normalizeText(vendorName);
        if (normalizedName == null) {
            return null;
        }
        if (vendorIds.containsKey(normalizedName)) {
            return vendorIds.get(normalizedName);
        }
        VendorEntity existing = vendorRepository.findByName(normalizedName).orElse(null);
        if (existing != null) {
            vendorIds.put(normalizedName, existing.getId());
            return existing.getId();
        }
        UpstreamVendor upstream = vendorsByName.get(normalizedName);
        VendorEntity vendor = new VendorEntity();
        vendor.setName(normalizedName);
        vendor.setDescription(upstream == null ? null : upstream.getDescription());
        vendor.setIcon(upstream == null ? null : upstream.getIcon());
        vendor.setStatus(chooseStatus(upstream == null ? null : upstream.getStatus(), STATUS_ENABLED));
        long now = Instant.now().getEpochSecond();
        vendor.setCreatedTime(now);
        vendor.setUpdatedTime(now);
        vendorRepository.insert(vendor);
        vendorIds.put(normalizedName, vendor.getId());
        counters.createdVendors++;
        return vendor.getId();
    }

    private List<ModelSyncConflict> findConflicts(Map<String, UpstreamModel> upstreamByName,
                                                   Map<Integer, String> vendorNames) {
        List<ModelSyncConflict> conflicts = new ArrayList<>();
        for (ModelEntity local : modelRepository.listMetadata()) {
            if (isSyncDisabled(local)) {
                continue;
            }
            UpstreamModel upstream = upstreamByName.get(local.getModelName());
            if (upstream == null) {
                continue;
            }
            List<ModelSyncConflictField> fields = new ArrayList<>();
            addTextConflict(fields, "description", local.getDescription(), upstream.getDescription());
            addTextConflict(fields, "icon", local.getIcon(), upstream.getIcon());
            addTextConflict(fields, "tags", local.getTags(), upstream.getTags());
            addTextConflict(fields, "vendor", vendorNames.get(local.getVendorId()), upstream.getVendorName());
            addValueConflict(fields, "name_rule", local.getNameRule(), defaultValue(upstream.getNameRule(), NAME_RULE_EXACT));
            addValueConflict(fields, "status", local.getStatus(), chooseStatus(upstream.getStatus(), local.getStatus()));
            if (!fields.isEmpty()) {
                conflicts.add(new ModelSyncConflict(local.getModelName(), fields));
            }
        }
        return conflicts;
    }

    private void addTextConflict(List<ModelSyncConflictField> fields, String field, String local, String upstream) {
        if (!equalTrimmed(local, upstream)) {
            fields.add(new ModelSyncConflictField(field, local, upstream));
        }
    }

    private void addValueConflict(List<ModelSyncConflictField> fields, String field, Integer local, Integer upstream) {
        if (local == null ? upstream != null : !local.equals(upstream)) {
            fields.add(new ModelSyncConflictField(field, local, upstream));
        }
    }

    private Map<Integer, String> loadVendorNames() {
        Map<Integer, String> names = new HashMap<>();
        for (VendorEntity vendor : vendorRepository.listMetadata()) {
            names.put(vendor.getId(), vendor.getName());
        }
        return names;
    }

    private List<String> findSyncableMissingModels(Map<String, UpstreamModel> upstreamByName) {
        List<String> result = new ArrayList<>();
        for (String modelName : missingModelQueryService.listMissingModels()) {
            if (upstreamByName.containsKey(modelName)) {
                result.add(modelName);
            }
        }
        return result;
    }

    private Map<String, UpstreamModel> mapModels(List<UpstreamModel> models) {
        Map<String, UpstreamModel> result = new LinkedHashMap<>();
        for (UpstreamModel model : models) result.put(model.getModelName(), model);
        return result;
    }

    private Map<String, UpstreamVendor> mapVendors(List<UpstreamVendor> vendors) {
        Map<String, UpstreamVendor> result = new LinkedHashMap<>();
        for (UpstreamVendor vendor : vendors) result.put(vendor.getName(), vendor);
        return result;
    }

    private List<ModelSyncOverwriteRequest> normalizeOverwriteRequests(ModelSyncRequest request) {
        if (request == null || request.getOverwrite() == null) return List.of();
        List<ModelSyncOverwriteRequest> result = new ArrayList<>();
        for (ModelSyncOverwriteRequest item : request.getOverwrite()) {
            if (item != null && normalizeText(item.getModelName()) != null) {
                item.setModelName(item.getModelName().trim());
                result.add(item);
            }
        }
        return result;
    }

    private Set<String> acceptedFields(List<String> fields) {
        Set<String> result = new LinkedHashSet<>();
        if (fields == null) return result;
        for (String field : fields) {
            String normalized = normalizeText(field);
            if (normalized != null && OVERWRITABLE_FIELDS.contains(normalized.toLowerCase(Locale.ROOT))) {
                result.add(normalized.toLowerCase(Locale.ROOT));
            }
        }
        return result;
    }

    private ModelSyncSource resolveSource(String locale) {
        String base = System.getenv().getOrDefault("SYNC_UPSTREAM_BASE", DEFAULT_UPSTREAM_BASE).replaceAll("/+$", "");
        String normalized = locale == null ? "" : locale.trim().toLowerCase(Locale.ROOT);
        if ("en".equals(normalized) || "ja".equals(normalized)) {
            return new ModelSyncSource(locale, base + "/api/i18n/" + normalized + "/newapi/models.json",
                    base + "/api/i18n/" + normalized + "/newapi/vendors.json");
        }
        return new ModelSyncSource(locale, base + "/api/newapi/models.json", base + "/api/newapi/vendors.json");
    }

    private ModelSyncResult emptyResult(ModelSyncSource source) {
        return new ModelSyncResult(0, 0, 0, List.of(), List.of(), List.of(), source);
    }

    private I18nBusinessException upstreamFetchFailed(Throwable exception) {
        log.warn("Upstream model fetch failed, reason={}", safeError(exception));
        return new I18nBusinessException(ErrorCode.BAD_GATEWAY, I18nMessageKeys.MODEL_GET_FAILED);
    }

    private void ensurePersistenceAvailable() {
        if (!modelRepository.isPersistenceAvailable() || !vendorRepository.isPersistenceAvailable()) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.MODEL_GET_LIST_FAILED);
        }
    }

    private void pauseRetry(int attempt) {
        try {
            Thread.sleep(200L * (1L << attempt));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        }
    }

    private String text(JsonNode item, String field) {
        // Go 结构体的字符串零值为空串，覆盖同步时必须保留这一语义。
        return item.hasNonNull(field) ? item.get(field).asText() : "";
    }

    private Integer integer(JsonNode item, String field) {
        return item.hasNonNull(field) && item.get(field).canConvertToInt() ? item.get(field).intValue() : null;
    }

    private boolean isSyncDisabled(ModelEntity entity) {
        return Integer.valueOf(0).equals(entity.getSyncOfficial());
    }

    private boolean equalTrimmed(String left, String right) {
        String normalizedLeft = normalizeText(left);
        String normalizedRight = normalizeText(right);
        return normalizedLeft == null ? normalizedRight == null : normalizedLeft.equals(normalizedRight);
    }

    private Integer defaultValue(Integer value, Integer defaultValue) {
        return value == null ? defaultValue : value;
    }

    private Integer chooseStatus(Integer primary, Integer fallback) {
        if (Integer.valueOf(0).equals(primary) && fallback != null && fallback != 0) {
            return fallback;
        }
        if (primary != null && primary != 0) {
            return primary;
        }
        return STATUS_ENABLED;
    }

    private String normalizeText(String value) {
        if (value == null) return null;
        String normalized = value.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String safeError(Throwable exception) {
        return exception == null || exception.getMessage() == null ? "unknown" : exception.getMessage();
    }

    private static class SyncCounters {
        private int createdModels;
        private int createdVendors;
        private int updatedModels;
        private final List<String> skippedModels = new ArrayList<>();
        private final List<String> createdList = new ArrayList<>();
        private final List<String> updatedList = new ArrayList<>();

        private boolean hasModelChanges() {
            return createdModels > 0 || updatedModels > 0;
        }

        private ModelSyncResult toResult(ModelSyncSource source) {
            return new ModelSyncResult(createdModels, createdVendors, updatedModels, skippedModels,
                    createdList, updatedList, source);
        }
    }
}
