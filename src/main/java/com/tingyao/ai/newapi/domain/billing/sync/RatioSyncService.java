package com.tingyao.ai.newapi.domain.billing.sync;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.query.RatioExportService;
import com.tingyao.ai.newapi.domain.channel.ChannelKeyQueryService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.RemoteContentResponse;
import com.tingyao.ai.newapi.infrastructure.security.ssrf.SsrfProtectedRemoteContentClient;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncChannelView;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncDifferenceView;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncRequest;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncResponse;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncTestResultView;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncUpstreamRequest;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 拉取上游倍率并生成只读差异预览。 */
@Service
public class RatioSyncService {

    private static final Logger log = LoggerFactory.getLogger(RatioSyncService.class);
    private static final int MAX_RESPONSE_BYTES = 10 * 1024 * 1024;
    private static final int DEFAULT_TIMEOUT_SECONDS = 10;
    private static final String DEFAULT_ENDPOINT = "/api/pricing";
    private static final List<String> SYNC_FIELDS = List.of(
            "model_ratio", "completion_ratio", "cache_ratio", "create_cache_ratio", "image_ratio",
            "audio_ratio", "audio_completion_ratio", "model_price", "billing_mode", "billing_expr");

    private final ChannelRepository channelRepository;
    private final ChannelKeyQueryService channelKeyQueryService;
    private final OptionService optionService;
    private final RatioExportService ratioExportService;
    private final SsrfProtectedRemoteContentClient remoteContentClient;
    private final RatioSyncExecutor ratioSyncExecutor;
    private final ObjectMapper objectMapper;

    public RatioSyncService(ChannelRepository channelRepository,
                            ChannelKeyQueryService channelKeyQueryService,
                            OptionService optionService,
                            RatioExportService ratioExportService,
                            SsrfProtectedRemoteContentClient remoteContentClient,
                            RatioSyncExecutor ratioSyncExecutor,
                            ObjectMapper objectMapper) {
        this.channelRepository = channelRepository;
        this.channelKeyQueryService = channelKeyQueryService;
        this.optionService = optionService;
        this.ratioExportService = ratioExportService;
        this.remoteContentClient = remoteContentClient;
        this.ratioSyncExecutor = ratioSyncExecutor;
        this.objectMapper = objectMapper;
    }

    public List<RatioSyncChannelView> listSyncableChannels() {
        List<RatioSyncChannelView> result = new ArrayList<>();
        for (ChannelEntity channel : channelRepository.listAll()) {
            if (channel.getBaseUrl() != null && !channel.getBaseUrl().isBlank()) {
                result.add(toChannelView(channel));
            }
        }
        result.add(new RatioSyncChannelView(-100, "官方倍率预设", "https://basellm.github.io", 1, 0));
        result.add(new RatioSyncChannelView(-101, "models.dev 价格预设", "https://models.dev", 1, 0));
        return result;
    }

    public RatioSyncResponse fetch(RatioSyncRequest request) {
        List<RatioSyncUpstream> upstreams = buildUpstreams(request);
        if (upstreams.isEmpty()) {
            return null;
        }
        int timeoutSeconds = request == null || request.getTimeout() == null || request.getTimeout() <= 0
                ? DEFAULT_TIMEOUT_SECONDS : request.getTimeout();
        List<Future<RatioSyncFetchResult>> futures = new ArrayList<>();
        for (RatioSyncUpstream upstream : upstreams) {
            futures.add(ratioSyncExecutor.getExecutor().submit(() -> fetchOne(upstream, timeoutSeconds)));
        }
        List<RatioSyncFetchResult> results = new ArrayList<>();
        for (Future<RatioSyncFetchResult> future : futures) {
            try {
                results.add(future.get());
            } catch (Exception exception) {
                results.add(RatioSyncFetchResult.failure("unknown", "upstream fetch interrupted"));
            }
        }
        return new RatioSyncResponse(buildDifferences(loadLocalData(), results), buildTestResults(results));
    }

    private RatioSyncChannelView toChannelView(ChannelEntity channel) {
        return new RatioSyncChannelView(channel.getId(), channel.getName(), channel.getBaseUrl(),
                channel.getStatus() == null ? 0 : channel.getStatus(), channel.getType() == null ? 0 : channel.getType());
    }

    private List<RatioSyncUpstream> buildUpstreams(RatioSyncRequest request) {
        if (request != null && request.getUpstreams() != null && !request.getUpstreams().isEmpty()) {
            List<RatioSyncUpstream> result = new ArrayList<>();
            for (RatioSyncUpstreamRequest upstream : request.getUpstreams()) {
                if (upstream == null || isBlank(upstream.getName()) || !isHttpUrl(upstream.getBaseUrl())) continue;
                result.add(new RatioSyncUpstream(upstream.getId(), upstream.getName(), trimUrl(upstream.getBaseUrl()),
                        isBlank(upstream.getEndpoint()) ? DEFAULT_ENDPOINT : upstream.getEndpoint(), null));
            }
            return result;
        }
        if (request == null || request.getChannelIds() == null || request.getChannelIds().isEmpty()) return List.of();
        List<RatioSyncUpstream> result = new ArrayList<>();
        for (ChannelEntity channel : channelRepository.listByIds(request.getChannelIds())) {
            if (isHttpUrl(channel.getBaseUrl())) {
                result.add(new RatioSyncUpstream(channel.getId(), displayName(channel), trimUrl(channel.getBaseUrl()),
                        DEFAULT_ENDPOINT, channel));
            }
        }
        return result;
    }

    private RatioSyncFetchResult fetchOne(RatioSyncUpstream upstream, int timeoutSeconds) {
        String url;
        Map<String, String> headers = Map.of();
        try {
            url = buildRequestUrl(upstream);
            if ("openrouter".equals(upstream.getEndpoint())) {
                if (upstream.getChannelId() == null) return RatioSyncFetchResult.failure(upstream.getName(), "OpenRouter key is unavailable");
                headers = Map.of("Authorization", "Bearer " + channelKeyQueryService.getRawKey(upstream.getChannelId()));
            }
            byte[] body = requestWithRetry(url, headers, timeoutSeconds, upstream.getName());
            return parseResponse(upstream, url, body);
        } catch (Exception exception) {
            log.warn("Ratio sync upstream fetch failed, name={}, reason={}", upstream.getName(), exception.getMessage());
            return RatioSyncFetchResult.failure(upstream.getName(), safeError(exception));
        }
    }

    private String buildRequestUrl(RatioSyncUpstream upstream) {
        if ("openrouter".equals(upstream.getEndpoint())) return trimUrl(upstream.getBaseUrl()) + "/v1/models";
        if (isHttpUrl(upstream.getEndpoint())) return upstream.getEndpoint();
        String endpoint = upstream.getEndpoint().startsWith("/") ? upstream.getEndpoint() : "/" + upstream.getEndpoint();
        return trimUrl(upstream.getBaseUrl()) + endpoint;
    }

    private byte[] requestWithRetry(String url, Map<String, String> headers, int timeoutSeconds, String name) throws IOException {
        IOException failure = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try (RemoteContentResponse response = remoteContentClient.get(url, headers, Duration.ofSeconds(timeoutSeconds))) {
                if (response.getStatusCode() != 200) throw new IOException("upstream returned HTTP " + response.getStatusCode());
                return readLimited(response.getBody());
            } catch (IOException exception) {
                failure = exception;
                if (attempt < 2) pauseRetry(attempt);
            }
        }
        throw failure == null ? new IOException("upstream request failed: " + name) : failure;
    }

    private byte[] readLimited(InputStream inputStream) throws IOException {
        byte[] buffer = new byte[8192];
        int total = 0;
        java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream();
        for (int count; (count = inputStream.read(buffer)) != -1;) {
            total += count;
            if (total > MAX_RESPONSE_BYTES) throw new IOException("upstream response exceeds 10 MiB");
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private void pauseRetry(int attempt) throws IOException {
        try {
            Thread.sleep(200L << attempt);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IOException("upstream retry interrupted", exception);
        }
    }

    private RatioSyncFetchResult parseResponse(RatioSyncUpstream upstream, String url, byte[] body) throws IOException {
        JsonNode root = objectMapper.readTree(body);
        if ("openrouter".equals(upstream.getEndpoint())) return RatioSyncFetchResult.success(upstream.getName(), parseOpenRouter(root), false);
        if (isModelsDevUrl(url)) return RatioSyncFetchResult.success(upstream.getName(), parseModelsDev(root), false);
        JsonNode data = root.path("data");
        if (data.isObject() && hasSyncField(data)) return RatioSyncFetchResult.success(upstream.getName(), parseRatioMap(data), false);
        if (data.isArray()) return RatioSyncFetchResult.success(upstream.getName(), parsePricing(data), true);
        throw new IOException("unrecognized upstream response format");
    }

    private Map<String, Map<String, Object>> parseRatioMap(JsonNode data) {
        Map<String, Map<String, Object>> result = emptyData();
        for (String field : SYNC_FIELDS) {
            JsonNode values = data.path(field);
            if (!values.isObject()) continue;
            values.fields().forEachRemaining(entry -> result.get(field).put(entry.getKey(), jsonValue(entry.getValue())));
        }
        return result;
    }

    private Map<String, Map<String, Object>> parsePricing(JsonNode data) {
        Map<String, Map<String, Object>> result = emptyData();
        for (JsonNode item : data) {
            String model = item.path("model_name").asText("");
            if (model.isBlank()) continue;
            if ("tiered_expr".equals(item.path("billing_mode").asText()) && !item.path("billing_expr").asText().isBlank()) {
                result.get("billing_mode").put(model, "tiered_expr");
                result.get("billing_expr").put(model, item.path("billing_expr").asText());
            }
            if (item.path("quota_type").asInt() == 1) result.get("model_price").put(model, item.path("model_price").decimalValue());
            else {
                result.get("model_ratio").put(model, item.path("model_ratio").decimalValue());
                result.get("completion_ratio").put(model, item.path("completion_ratio").decimalValue());
            }
            copyOptionalNumber(item, result, model, "cache_ratio");
            copyOptionalNumber(item, result, model, "create_cache_ratio");
            copyOptionalNumber(item, result, model, "image_ratio");
            copyOptionalNumber(item, result, model, "audio_ratio");
            copyOptionalNumber(item, result, model, "audio_completion_ratio");
        }
        return result;
    }

    private Map<String, Map<String, Object>> parseOpenRouter(JsonNode root) {
        Map<String, Map<String, Object>> result = emptyData();
        for (JsonNode model : root.path("data")) {
            String name = model.path("id").asText("");
            BigDecimal input = decimal(model.path("pricing").path("prompt"));
            BigDecimal output = decimal(model.path("pricing").path("completion"));
            if (name.isBlank() || input == null || output == null || input.signum() < 0 || output.signum() < 0) continue;
            if (input.signum() == 0 && output.signum() == 0) { result.get("model_ratio").put(name, BigDecimal.ZERO); continue; }
            if (input.signum() == 0) continue;
            result.get("model_ratio").put(name, input.multiply(BigDecimal.valueOf(500000L)));
            result.get("completion_ratio").put(name, output.divide(input, 12, java.math.RoundingMode.HALF_UP));
            BigDecimal cache = decimal(model.path("pricing").path("input_cache_read"));
            if (cache != null && cache.signum() >= 0) result.get("cache_ratio").put(name, cache.divide(input, 12, java.math.RoundingMode.HALF_UP));
        }
        return result;
    }

    private Map<String, Map<String, Object>> parseModelsDev(JsonNode root) {
        Map<String, JsonNode> selected = new LinkedHashMap<>();
        List<String> providers = new ArrayList<>();
        root.fieldNames().forEachRemaining(providers::add);
        providers.sort(Comparator.naturalOrder());
        for (String provider : providers) {
            JsonNode models = root.path(provider).path("models");
            models.fields().forEachRemaining(entry -> chooseModelsDevCandidate(selected, entry.getKey(), entry.getValue()));
        }
        Map<String, Map<String, Object>> result = emptyData();
        for (Map.Entry<String, JsonNode> entry : selected.entrySet()) {
            JsonNode cost = entry.getValue().path("cost");
            BigDecimal input = decimal(cost.path("input"));
            BigDecimal output = decimal(cost.path("output"));
            if (input == null || input.signum() < 0 || (input.signum() == 0 && output != null && output.signum() > 0)) continue;
            if (input.signum() == 0) { result.get("model_ratio").put(entry.getKey(), BigDecimal.ZERO); continue; }
            result.get("model_ratio").put(entry.getKey(), input.divide(BigDecimal.valueOf(2), 12, java.math.RoundingMode.HALF_UP));
            if (output != null) result.get("completion_ratio").put(entry.getKey(), output.divide(input, 12, java.math.RoundingMode.HALF_UP));
            BigDecimal cache = decimal(cost.path("cache_read"));
            if (cache != null && cache.signum() >= 0) result.get("cache_ratio").put(entry.getKey(), cache.divide(input, 12, java.math.RoundingMode.HALF_UP));
        }
        return result;
    }

    private void chooseModelsDevCandidate(Map<String, JsonNode> selected, String name, JsonNode candidate) {
        BigDecimal nextInput = decimal(candidate.path("cost").path("input"));
        if (nextInput == null || nextInput.signum() < 0) return;
        JsonNode current = selected.get(name);
        BigDecimal currentInput = current == null ? null : decimal(current.path("cost").path("input"));
        if (currentInput == null || (nextInput.signum() > 0 && (currentInput.signum() == 0 || nextInput.compareTo(currentInput) < 0))) selected.put(name, candidate);
    }

    private Map<String, Map<String, RatioSyncDifferenceView>> buildDifferences(Map<String, Map<String, Object>> local, List<RatioSyncFetchResult> results) {
        Set<String> models = new LinkedHashSet<>();
        collectModels(models, local);
        for (RatioSyncFetchResult result : results) if (result.isSuccess()) collectModels(models, result.getData());
        Map<String, Map<String, RatioSyncDifferenceView>> differences = new LinkedHashMap<>();
        for (String model : models) {
            Map<String, RatioSyncDifferenceView> fields = new LinkedHashMap<>();
            for (String field : SYNC_FIELDS) {
                Object current = local.get(field).get(model);
                Map<String, Object> upstreams = new LinkedHashMap<>();
                Map<String, Boolean> confidence = new LinkedHashMap<>();
                boolean changed = false;
                for (RatioSyncFetchResult result : results) {
                    if (!result.isSuccess()) continue;
                    Object upstream = result.getData().get(field).get(model);
                    if (upstream != null && valuesEqual(current, upstream)) upstream = "same";
                    if (current == null && upstream != null) changed = true;
                    if (current != null && upstream != null && !"same".equals(upstream)) changed = true;
                    upstreams.put(result.getName(), upstream);
                    confidence.put(result.getName(), isConfident(result, model));
                }
                if (changed) fields.put(field, new RatioSyncDifferenceView(current, upstreams, confidence));
            }
            if (!fields.isEmpty()) differences.put(model, fields);
        }
        return differences;
    }

    private Map<String, Map<String, Object>> loadLocalData() {
        Map<String, Map<String, Object>> result = emptyData();
        copySnapshot(result, "model_ratio", ratioExportService.getExposedData().getModelRatio());
        copySnapshot(result, "completion_ratio", ratioExportService.getExposedData().getCompletionRatio());
        copySnapshot(result, "cache_ratio", ratioExportService.getExposedData().getCacheRatio());
        copySnapshot(result, "create_cache_ratio", ratioExportService.getExposedData().getCreateCacheRatio());
        copySnapshot(result, "model_price", ratioExportService.getExposedData().getModelPrice());
        readOptionMap(result, "ImageRatio", "image_ratio");
        readOptionMap(result, "AudioRatio", "audio_ratio");
        readOptionMap(result, "AudioCompletionRatio", "audio_completion_ratio");
        readOptionMap(result, "billing_setting.billing_mode", "billing_mode");
        readOptionMap(result, "billing_setting.billing_expr", "billing_expr");
        return result;
    }

    private void readOptionMap(Map<String, Map<String, Object>> target, String option, String field) {
        try {
            String value = optionService.getValue(option).orElse("{}");
            Map<String, Object> values = objectMapper.readValue(value, new TypeReference<>() { });
            if (values != null) target.get(field).putAll(values);
        } catch (Exception exception) { log.warn("Ratio sync local option ignored, option={}", option); }
    }

    private List<RatioSyncTestResultView> buildTestResults(List<RatioSyncFetchResult> results) {
        List<RatioSyncTestResultView> views = new ArrayList<>();
        for (RatioSyncFetchResult result : results) views.add(new RatioSyncTestResultView(result.getName(), result.isSuccess() ? "success" : "error", result.getError()));
        return views;
    }

    private Map<String, Map<String, Object>> emptyData() {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (String field : SYNC_FIELDS) result.put(field, new LinkedHashMap<>());
        return result;
    }
    private void copySnapshot(Map<String, Map<String, Object>> target, String field, Map<String, BigDecimal> values) {
        target.get(field).putAll(values);
    }

    private void copyOptionalNumber(JsonNode item, Map<String, Map<String, Object>> target,
                                    String model, String field) {
        if (item.hasNonNull(field)) {
            target.get(field).put(model, item.get(field).decimalValue());
        }
    }

    private boolean hasSyncField(JsonNode node) {
        for (String field : SYNC_FIELDS) {
            if (node.has(field)) return true;
        }
        return false;
    }

    private void collectModels(Set<String> target, Map<String, Map<String, Object>> data) {
        for (Map<String, Object> values : data.values()) {
            target.addAll(values.keySet());
        }
    }

    private boolean isConfident(RatioSyncFetchResult result, String model) {
        if (!result.isPricingFormat()) return true;
        Object modelRatio = result.getData().get("model_ratio").get(model);
        Object completionRatio = result.getData().get("completion_ratio").get(model);
        return !valuesEqual(modelRatio, BigDecimal.valueOf(37.5))
                || !valuesEqual(completionRatio, BigDecimal.ONE);
    }

    private boolean valuesEqual(Object left, Object right) {
        if (left == null || right == null) return left == right;
        BigDecimal leftValue = toDecimal(left);
        BigDecimal rightValue = toDecimal(right);
        if (leftValue == null || rightValue == null) return left.equals(right);
        return leftValue.subtract(rightValue).abs().compareTo(new BigDecimal("0.000000001")) <= 0;
    }

    private Object jsonValue(JsonNode node) {
        if (node.isNumber()) return node.decimalValue();
        if (node.isTextual()) return node.asText();
        return objectMapper.convertValue(node, Object.class);
    }

    private BigDecimal decimal(JsonNode node) {
        try {
            return node == null || node.isMissingNode() || node.isNull() ? null : new BigDecimal(node.asText());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private BigDecimal toDecimal(Object value) {
        try {
            return value instanceof Number number ? new BigDecimal(number.toString()) : new BigDecimal(String.valueOf(value));
        } catch (Exception exception) {
            return null;
        }
    }

    private boolean isModelsDevUrl(String url) {
        try {
            URI uri = URI.create(url);
            return "models.dev".equalsIgnoreCase(uri.getHost()) && "/api.json".equals(uri.getPath());
        } catch (Exception exception) {
            return false;
        }
    }

    private boolean isHttpUrl(String url) {
        try {
            String scheme = URI.create(url == null ? "" : url.trim()).getScheme();
            return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        } catch (Exception exception) {
            return false;
        }
    }

    private String trimUrl(String value) {
        return value.replaceFirst("/+$", "");
    }

    private String displayName(ChannelEntity channel) {
        return channel.getName() + "(" + channel.getId() + ")";
    }

    private String safeError(Exception exception) {
        String message = exception.getMessage();
        return message == null || message.isBlank() ? "upstream request failed" : message;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
