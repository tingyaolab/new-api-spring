package com.tingyao.ai.newapi.domain.uptime;

import com.fasterxml.jackson.databind.JsonNode;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeGroupResult;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeKumaGroupConfig;
import com.tingyao.ai.newapi.domain.uptime.model.UptimeMonitor;
import com.tingyao.ai.newapi.infrastructure.integration.uptime.UptimeKumaHttpClient;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** 并发聚合多个 Uptime Kuma 状态页。 */
@Service
public class UptimeKumaService {

    /** 上游失败降级日志。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(UptimeKumaService.class);

    /** 状态页元数据路径。 */
    private static final String STATUS_PATH = "/api/status-page/";

    /** 状态页心跳路径。 */
    private static final String HEARTBEAT_PATH = "/api/status-page/heartbeat/";

    /** 24 小时在线率键后缀。 */
    private static final String UPTIME_KEY_SUFFIX = "_24";

    /** Go 整体聚合超时秒数。 */
    private static final long REQUEST_TIMEOUT_SECONDS = 30L;

    private final UptimeKumaSettingsResolver settingsResolver;
    private final UptimeKumaHttpClient httpClient;

    public UptimeKumaService(UptimeKumaSettingsResolver settingsResolver,
                            UptimeKumaHttpClient httpClient) {
        this.settingsResolver = settingsResolver;
        this.httpClient = httpClient;
    }

    public List<UptimeGroupResult> getStatus() {
        List<UptimeKumaGroupConfig> groups = settingsResolver.resolve();
        if (groups.isEmpty()) {
            return List.of();
        }

        List<CompletableFuture<UptimeGroupResult>> groupFutures = new ArrayList<>();
        // 每个分组立即发起两个非阻塞请求，实现跨分组并发且不创建临时线程池。
        for (UptimeKumaGroupConfig group : groups) {
            groupFutures.add(fetchGroup(group));
        }
        awaitGroups(groupFutures);
        return collectResults(groups, groupFutures);
    }

    private CompletableFuture<UptimeGroupResult> fetchGroup(UptimeKumaGroupConfig group) {
        UptimeGroupResult emptyResult = UptimeGroupResult.empty(group.getCategoryName());
        if (group.getUrl().isEmpty() || group.getSlug().isEmpty()) {
            return CompletableFuture.completedFuture(emptyResult);
        }

        String baseUrl = removeOneTrailingSlash(group.getUrl());
        // 同组两个端点并发请求，任一失败都按 Go 语义降级为空监控列表。
        CompletableFuture<JsonNode> statusFuture = httpClient.getJson(baseUrl + STATUS_PATH + group.getSlug());
        CompletableFuture<JsonNode> heartbeatFuture = httpClient.getJson(baseUrl + HEARTBEAT_PATH + group.getSlug());
        return statusFuture.thenCombine(
                        heartbeatFuture,
                        (statusData, heartbeatData) -> mapGroup(group, statusData, heartbeatData))
                .exceptionally(exception -> {
                    LOGGER.warn("Uptime Kuma group fetch failed, categoryName={}, reason={}",
                            group.getCategoryName(), exception.getMessage());
                    return emptyResult;
                });
    }

    private UptimeGroupResult mapGroup(UptimeKumaGroupConfig group,
                                       JsonNode statusData,
                                       JsonNode heartbeatData) {
        List<UptimeMonitor> monitors = new ArrayList<>();
        JsonNode publicGroupList = statusData.path("publicGroupList");
        if (!publicGroupList.isArray()) {
            return UptimeGroupResult.empty(group.getCategoryName());
        }
        for (JsonNode publicGroup : publicGroupList) {
            // publicGroupList 决定监控项顺序和前端子分组名称。
            appendMonitors(monitors, publicGroup, heartbeatData);
        }
        return new UptimeGroupResult(group.getCategoryName(), monitors);
    }

    private void appendMonitors(List<UptimeMonitor> monitors,
                                JsonNode publicGroup,
                                JsonNode heartbeatData) {
        JsonNode monitorList = publicGroup.path("monitorList");
        if (!monitorList.isArray()) {
            return;
        }
        String groupName = readText(publicGroup, "name");
        for (JsonNode monitorNode : monitorList) {
            int monitorId = readInt(monitorNode, "id");
            String monitorKey = Integer.toString(monitorId);
            double uptime = readDouble(heartbeatData.path("uptimeList"), monitorKey + UPTIME_KEY_SUFFIX);
            int status = readFirstHeartbeatStatus(heartbeatData.path("heartbeatList"), monitorKey);
            monitors.add(new UptimeMonitor(
                    readText(monitorNode, "name"),
                    uptime,
                    status,
                    groupName.isEmpty() ? null : groupName));
        }
    }

    private void awaitGroups(List<CompletableFuture<UptimeGroupResult>> groupFutures) {
        CompletableFuture<Void> allGroups = CompletableFuture.allOf(
                groupFutures.toArray(new CompletableFuture[0]));
        try {
            allGroups.get(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            cancelIncomplete(groupFutures);
            LOGGER.warn("Uptime Kuma aggregation interrupted");
        } catch (TimeoutException exception) {
            cancelIncomplete(groupFutures);
            LOGGER.warn("Uptime Kuma aggregation timed out after {} seconds", REQUEST_TIMEOUT_SECONDS);
        } catch (Exception exception) {
            LOGGER.warn("Uptime Kuma aggregation failed, reason={}", exception.getMessage());
        }
    }

    private List<UptimeGroupResult> collectResults(
            List<UptimeKumaGroupConfig> groups,
            List<CompletableFuture<UptimeGroupResult>> groupFutures) {
        List<UptimeGroupResult> results = new ArrayList<>();
        // 预配置顺序必须保持；未完成或异常分组使用带分类名的空壳结果。
        for (int index = 0; index < groups.size(); index++) {
            UptimeGroupResult emptyResult = UptimeGroupResult.empty(groups.get(index).getCategoryName());
            CompletableFuture<UptimeGroupResult> groupFuture = groupFutures.get(index);
            results.add(groupFuture.isDone() && !groupFuture.isCompletedExceptionally()
                    ? groupFuture.getNow(emptyResult)
                    : emptyResult);
        }
        return results;
    }

    private void cancelIncomplete(List<CompletableFuture<UptimeGroupResult>> groupFutures) {
        for (CompletableFuture<UptimeGroupResult> groupFuture : groupFutures) {
            if (!groupFuture.isDone()) {
                groupFuture.cancel(true);
            }
        }
    }

    private String removeOneTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String readText(JsonNode objectNode, String fieldName) {
        JsonNode valueNode = objectNode.get(fieldName);
        return valueNode != null && valueNode.isTextual() ? valueNode.textValue() : "";
    }

    private int readInt(JsonNode objectNode, String fieldName) {
        JsonNode valueNode = objectNode.get(fieldName);
        return valueNode != null && valueNode.isIntegralNumber() ? valueNode.intValue() : 0;
    }

    private double readDouble(JsonNode objectNode, String fieldName) {
        JsonNode valueNode = objectNode.get(fieldName);
        return valueNode != null && valueNode.isNumber() ? valueNode.doubleValue() : 0.0D;
    }

    private int readFirstHeartbeatStatus(JsonNode heartbeatList, String monitorKey) {
        JsonNode heartbeats = heartbeatList.get(monitorKey);
        if (heartbeats == null || !heartbeats.isArray() || heartbeats.isEmpty()) {
            return 0;
        }
        return readInt(heartbeats.get(0), "status");
    }
}
