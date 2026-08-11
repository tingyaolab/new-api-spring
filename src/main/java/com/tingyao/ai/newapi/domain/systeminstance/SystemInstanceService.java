package com.tingyao.ai.newapi.domain.systeminstance;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.entity.SystemInstanceEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.repository.SystemInstanceRepository;
import com.tingyao.ai.newapi.web.dto.systeminfo.SystemInstanceView;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class SystemInstanceService {

    public static final long STALE_AFTER_SECONDS = 90L;

    private static final String STATUS_ONLINE = "online";
    private static final String STATUS_STALE = "stale";
    private static final int SCHEMA_VERSION = 1;

    private final SystemInstanceRepository systemInstanceRepository;
    private final ObjectMapper objectMapper;
    private final NewApiProperties newApiProperties;
    private final Clock clock;
    private final long startedAt;
    private final String hostname;

    public SystemInstanceService(SystemInstanceRepository systemInstanceRepository,
                                 ObjectMapper objectMapper,
                                 NewApiProperties newApiProperties,
                                 Clock clock) {
        this.systemInstanceRepository = systemInstanceRepository;
        this.objectMapper = objectMapper;
        this.newApiProperties = newApiProperties;
        this.clock = clock;
        this.startedAt = nowSeconds();
        this.hostname = detectHostname();
    }

    public void reportCurrentInstance() {
        if (!systemInstanceRepository.isPersistenceAvailable()) {
            return;
        }
        long now = nowSeconds();
        // Go 端以 node_name 作为实例唯一键
        NodeIdentity identity = resolveNodeIdentity();
        SystemInstanceEntity instance = new SystemInstanceEntity();
        instance.setNodeName(identity.name());
        instance.setInfo(writeInfoJson(identity));
        instance.setStartedAt(startedAt);
        instance.setLastSeenAt(now);
        instance.setCreatedAt(now);
        instance.setUpdatedAt(now);
        systemInstanceRepository.upsert(instance);
    }

    public List<SystemInstanceView> listInstances() {
        long now = nowSeconds();
        return systemInstanceRepository.listInstances().stream()
                .map(instance -> toView(instance, now))
                .toList();
    }

    public long deleteStaleInstances() {
        return systemInstanceRepository.deleteStaleInstances(staleBeforeSeconds());
    }

    public long deleteStaleInstance(String nodeName) {
        // Go 单节点删除要求显式节点名
        if (nodeName == null || nodeName.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "node name is required");
        }
        boolean deleted = systemInstanceRepository.deleteStaleInstance(nodeName.trim(), staleBeforeSeconds());
        if (!deleted) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "instance is not stale or no longer exists");
        }
        return 1L;
    }

    private SystemInstanceView toView(SystemInstanceEntity instance, long now) {
        // 差值等于 90 秒仍视为在线
        String status = now - instance.getLastSeenAt() > STALE_AFTER_SECONDS ? STATUS_STALE : STATUS_ONLINE;
        return new SystemInstanceView(
                instance.getNodeName(),
                status,
                STALE_AFTER_SECONDS,
                instance.getStartedAt(),
                instance.getLastSeenAt(),
                readInfo(instance.getInfo()));
    }

    private String writeInfoJson(NodeIdentity identity) {
        try {
            return objectMapper.writeValueAsString(buildInfo(identity));
        } catch (JsonProcessingException exception) {
            // 心跳 JSON 失败代表本节点状态不可上报
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "System instance info is invalid");
        }
    }

    private Object readInfo(String rawInfo) {
        if (rawInfo == null || rawInfo.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(rawInfo, Object.class);
        } catch (JsonProcessingException exception) {
            // 历史脏数据不阻断实例列表
            return rawInfo;
        }
    }

    private Map<String, Object> buildInfo(NodeIdentity identity) {
        // 字段命名保持 Go JSON 结构
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("schema_version", SCHEMA_VERSION);
        info.put("node", buildNode(identity));
        info.put("role", Map.of("is_master", newApiProperties.getSystemTask().isMasterNode()));
        info.put("runtime", buildRuntime());
        info.put("host", Map.of("hostname", hostname));
        info.put("resources", buildResources());
        return info;
    }

    private Map<String, Object> buildNode(NodeIdentity identity) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("name", identity.name());
        node.put("source", identity.source());
        node.put("manually_configured", identity.manuallyConfigured());
        node.put("should_configure_manually", identity.shouldConfigureManually());
        return node;
    }

    private Map<String, Object> buildRuntime() {
        Map<String, Object> runtime = new LinkedHashMap<>();
        runtime.put("version", newApiProperties.getApp().getVersion());
        // 前端仍读取 goos/goarch 字段名
        runtime.put("goos", normalizeOsName(System.getProperty("os.name")));
        runtime.put("goarch", System.getProperty("os.arch", ""));
        runtime.put("started_at", startedAt);
        return runtime;
    }

    private Map<String, Object> buildResources() {
        Map<String, Object> resources = new LinkedHashMap<>();
        resources.put("cpu", Map.of("usage_percent", detectCpuUsagePercent()));
        resources.put("memory", Map.of("usage_percent", detectMemoryUsagePercent()));
        resources.put("storage", detectStorage());
        return resources;
    }

    private Map<String, Object> detectStorage() {
        try {
            // 以工作目录所在磁盘近似 Go 端运行盘
            FileStore fileStore = Files.getFileStore(Path.of(".").toAbsolutePath());
            long totalBytes = Math.max(0L, fileStore.getTotalSpace());
            long freeBytes = Math.max(0L, fileStore.getUsableSpace());
            long usedBytes = Math.max(0L, totalBytes - freeBytes);
            Map<String, Object> storage = new LinkedHashMap<>();
            storage.put("total_bytes", totalBytes);
            storage.put("used_bytes", usedBytes);
            storage.put("free_bytes", freeBytes);
            storage.put("used_percent", percent(usedBytes, totalBytes));
            return storage;
        } catch (IOException exception) {
            return emptyStorage();
        }
    }

    private Map<String, Object> emptyStorage() {
        Map<String, Object> storage = new LinkedHashMap<>();
        storage.put("total_bytes", 0L);
        storage.put("used_bytes", 0L);
        storage.put("free_bytes", 0L);
        storage.put("used_percent", 0.0D);
        return storage;
    }

    private double detectCpuUsagePercent() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean operatingSystemMXBean) {
            // JDK 返回 0-1，响应需百分比
            double cpuLoad = operatingSystemMXBean.getCpuLoad();
            return cpuLoad < 0D ? 0D : roundPercent(cpuLoad * 100D);
        }
        return 0D;
    }

    private double detectMemoryUsagePercent() {
        java.lang.management.OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
        if (bean instanceof com.sun.management.OperatingSystemMXBean operatingSystemMXBean) {
            long totalBytes = Math.max(0L, operatingSystemMXBean.getTotalMemorySize());
            long freeBytes = Math.max(0L, operatingSystemMXBean.getFreeMemorySize());
            return percent(totalBytes - freeBytes, totalBytes);
        }
        return 0D;
    }

    private NodeIdentity resolveNodeIdentity() {
        String configuredNodeName = newApiProperties.getSystemTask().getNodeName();
        if (configuredNodeName != null && !configuredNodeName.isBlank()) {
            return new NodeIdentity(configuredNodeName.trim(), "config", true, false);
        }
        // 未显式配置时沿用 Go 的 hostname 兜底语义
        String fallbackName = hostname == null || hostname.isBlank() ? "spring-node" : hostname;
        return new NodeIdentity(fallbackName, "hostname", false, true);
    }

    private String detectHostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (IOException exception) {
            return "";
        }
    }

    private String normalizeOsName(String osName) {
        if (osName == null || osName.isBlank()) {
            return "";
        }
        // 保持接近 Go runtime.GOOS
        String lowerName = osName.toLowerCase(Locale.ROOT);
        if (lowerName.contains("win")) {
            return "windows";
        }
        if (lowerName.contains("mac") || lowerName.contains("darwin")) {
            return "darwin";
        }
        if (lowerName.contains("linux")) {
            return "linux";
        }
        return lowerName.replace(' ', '_');
    }

    private double percent(long used, long total) {
        if (total <= 0L || used <= 0L) {
            return 0D;
        }
        return roundPercent((double) used * 100D / (double) total);
    }

    private double roundPercent(double value) {
        return Math.round(value * 100D) / 100D;
    }

    private long staleBeforeSeconds() {
        return nowSeconds() - STALE_AFTER_SECONDS;
    }

    private long nowSeconds() {
        return clock.instant().getEpochSecond();
    }
}
