package com.tingyao.ai.newapi.bootstrap.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "newapi")
public class NewApiProperties {

    private final Startup startup = new Startup();
    private final Option option = new Option();
    private final App app = new App();
    private final Datasource datasource = new Datasource();
    private final Redis redis = new Redis();
    private final Performance performance = new Performance();
    private final PerfMetrics perfMetrics = new PerfMetrics();
    private final SystemTask systemTask = new SystemTask();
    private final ChannelBalanceRefresh channelBalanceRefresh = new ChannelBalanceRefresh();
    private final RuntimeSync runtimeSync = new RuntimeSync();
    private final RateLimit rateLimit = new RateLimit();
    private final Security security = new Security();

    public Startup getStartup() {
        return startup;
    }

    public Option getOption() {
        return option;
    }

    public App getApp() {
        return app;
    }

    public Datasource getDatasource() {
        return datasource;
    }

    public Redis getRedis() {
        return redis;
    }

    public Performance getPerformance() {
        return performance;
    }

    public PerfMetrics getPerfMetrics() {
        return perfMetrics;
    }

    public SystemTask getSystemTask() {
        return systemTask;
    }

    public ChannelBalanceRefresh getChannelBalanceRefresh() {
        return channelBalanceRefresh;
    }

    public RuntimeSync getRuntimeSync() {
        return runtimeSync;
    }

    public RateLimit getRateLimit() {
        return rateLimit;
    }

    public Security getSecurity() {
        return security;
    }

    public static class Startup {
        private boolean failFast = true;

        public boolean isFailFast() {
            return failFast;
        }

        public void setFailFast(boolean failFast) {
            this.failFast = failFast;
        }
    }

    public static class Option {
        private boolean bootstrapEnabled = true;

        public boolean isBootstrapEnabled() {
            return bootstrapEnabled;
        }

        public void setBootstrapEnabled(boolean bootstrapEnabled) {
            this.bootstrapEnabled = bootstrapEnabled;
        }
    }

    public static class App {
        private String version = "0.1.0-SNAPSHOT";
        private String environment = "local";

        public String getVersion() {
            return version;
        }

        public void setVersion(String version) {
            this.version = version;
        }

        public String getEnvironment() {
            return environment;
        }

        public void setEnvironment(String environment) {
            this.environment = environment;
        }
    }

    public static class Datasource {
        private boolean enabled;
        private String url;
        private String username;
        private String password;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Redis {
        private boolean enabled;
        private String host;
        private int port = 6379;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host;
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }
    }

    public static class Performance {

        /** 运行日志目录，空表示未启用日志文件管理 */
        private String logDir = "";

        /** 当前活动日志文件，非空时清理会跳过 */
        private String currentLogPath = "";

        public String getLogDir() {
            return logDir;
        }

        public void setLogDir(String logDir) {
            this.logDir = logDir;
        }

        public String getCurrentLogPath() {
            return currentLogPath;
        }

        public void setCurrentLogPath(String currentLogPath) {
            this.currentLogPath = currentLogPath;
        }
    }

    /** 渠道余额自动刷新配置。 */
    public static class ChannelBalanceRefresh {

        /** 刷新间隔（分钟）；0 表示不启动，对齐 Go 未设置环境变量的行为。 */
        private int intervalMinutes;

        public int getIntervalMinutes() {
            return intervalMinutes;
        }

        public void setIntervalMinutes(int intervalMinutes) {
            this.intervalMinutes = intervalMinutes;
        }
    }

    /** 多节点内存快照同步配置。 */
    public static class RuntimeSync {

        /** 同步间隔秒数，非正数表示禁用。 */
        private int intervalSeconds = 60;

        public int getIntervalSeconds() {
            return intervalSeconds;
        }

        public void setIntervalSeconds(int intervalSeconds) {
            this.intervalSeconds = intervalSeconds;
        }
    }

    /**
     * 性能采样配置
     * 对应 Go pkg/perf_metrics 与 setting/perf_metrics_setting/config.go
     */
    public static class PerfMetrics {

        /** 是否启用性能采样生产链，默认启用 */
        private boolean enabled = true;

        /** 后台 flush 周期（分钟），默认 5 */
        private int flushIntervalMinutes = 5;

        /** 聚合桶粒度：minute / 5min / hour，默认 hour */
        private String bucketTime = "hour";

        /** 数据保留天数，0 表示不清理 */
        private int retentionDays = 0;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getFlushIntervalMinutes() {
            return flushIntervalMinutes;
        }

        public void setFlushIntervalMinutes(int flushIntervalMinutes) {
            this.flushIntervalMinutes = flushIntervalMinutes;
        }

        public String getBucketTime() {
            return bucketTime;
        }

        public void setBucketTime(String bucketTime) {
            this.bucketTime = bucketTime;
        }

        public int getRetentionDays() {
            return retentionDays;
        }

        public void setRetentionDays(int retentionDays) {
            this.retentionDays = retentionDays;
        }
    }

    /**
     * 系统任务调度配置
     * 对应 Go service/system_task.go 的 runner、scheduler 与 DB lease 参数
     */
    public static class SystemTask {

        /** 是否启用系统任务 runner */
        private boolean enabled = true;

        /** 是否作为 Master 节点执行后台任务 */
        private boolean masterNode = true;

        /** 节点名称，用于 runnerId 与排障 */
        private String nodeName = "spring-node";

        /** 空闲轮询间隔（秒），默认 15 */
        private int idleIntervalSeconds = 15;

        /** 调度器节流间隔（秒），默认 15 */
        private int schedulerIntervalSeconds = 15;

        /** 过期锁清理间隔（秒），默认 30 */
        private int staleLockIntervalSeconds = 30;

        /** 锁 TTL（秒），默认 60 */
        private int lockTtlSeconds = 60;

        /** worker 线程数，默认 4 */
        private int workerThreads = 4;

        /** 是否开启周期通道测试，默认关闭，避免本地环境误触发上游调用 */
        private boolean channelTestEnabled = false;

        /** 周期通道测试间隔（分钟），默认 10 */
        private int channelTestIntervalMinutes = 10;

        /** 是否开启周期上游模型巡检，默认关闭，避免本地环境误触发上游调用 */
        private boolean modelUpdateEnabled = false;

        /** 周期上游模型巡检间隔（分钟），默认 30 */
        private int modelUpdateIntervalMinutes = 30;

        /** 单通道非强制检测最小间隔（秒），默认 300 */
        private int modelUpdateMinCheckIntervalSeconds = 300;

        /** 是否启用异步任务轮询，对齐 Go UPDATE_TASK，默认开启 */
        private boolean asyncTaskPollEnabled = true;

        /** 异步任务轮询间隔（秒），默认 15 */
        private int asyncTaskPollIntervalSeconds = 15;

        /** 单轮最多查询的未完成任务数，对齐 Go TASK_QUERY_LIMIT */
        private int asyncTaskPollQueryLimit = 1000;

        /** 任务超时分钟数，0 表示不做超时推进，对齐 Go TASK_TIMEOUT_MINUTES */
        private int asyncTaskTimeoutMinutes = 1440;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isMasterNode() {
            return masterNode;
        }

        public void setMasterNode(boolean masterNode) {
            this.masterNode = masterNode;
        }

        public String getNodeName() {
            return nodeName;
        }

        public void setNodeName(String nodeName) {
            this.nodeName = nodeName;
        }

        public int getIdleIntervalSeconds() {
            return idleIntervalSeconds;
        }

        public void setIdleIntervalSeconds(int idleIntervalSeconds) {
            this.idleIntervalSeconds = idleIntervalSeconds;
        }

        public int getSchedulerIntervalSeconds() {
            return schedulerIntervalSeconds;
        }

        public void setSchedulerIntervalSeconds(int schedulerIntervalSeconds) {
            this.schedulerIntervalSeconds = schedulerIntervalSeconds;
        }

        public int getStaleLockIntervalSeconds() {
            return staleLockIntervalSeconds;
        }

        public void setStaleLockIntervalSeconds(int staleLockIntervalSeconds) {
            this.staleLockIntervalSeconds = staleLockIntervalSeconds;
        }

        public int getLockTtlSeconds() {
            return lockTtlSeconds;
        }

        public void setLockTtlSeconds(int lockTtlSeconds) {
            this.lockTtlSeconds = lockTtlSeconds;
        }

        public int getWorkerThreads() {
            return workerThreads;
        }

        public void setWorkerThreads(int workerThreads) {
            this.workerThreads = workerThreads;
        }

        public boolean isChannelTestEnabled() {
            return channelTestEnabled;
        }

        public void setChannelTestEnabled(boolean channelTestEnabled) {
            this.channelTestEnabled = channelTestEnabled;
        }

        public int getChannelTestIntervalMinutes() {
            return channelTestIntervalMinutes;
        }

        public void setChannelTestIntervalMinutes(int channelTestIntervalMinutes) {
            this.channelTestIntervalMinutes = channelTestIntervalMinutes;
        }

        public boolean isModelUpdateEnabled() {
            return modelUpdateEnabled;
        }

        public void setModelUpdateEnabled(boolean modelUpdateEnabled) {
            this.modelUpdateEnabled = modelUpdateEnabled;
        }

        public int getModelUpdateIntervalMinutes() {
            return modelUpdateIntervalMinutes;
        }

        public void setModelUpdateIntervalMinutes(int modelUpdateIntervalMinutes) {
            this.modelUpdateIntervalMinutes = modelUpdateIntervalMinutes;
        }

        public int getModelUpdateMinCheckIntervalSeconds() {
            return modelUpdateMinCheckIntervalSeconds;
        }

        public void setModelUpdateMinCheckIntervalSeconds(int modelUpdateMinCheckIntervalSeconds) {
            this.modelUpdateMinCheckIntervalSeconds = modelUpdateMinCheckIntervalSeconds;
        }

        public boolean isAsyncTaskPollEnabled() {
            return asyncTaskPollEnabled;
        }

        public void setAsyncTaskPollEnabled(boolean asyncTaskPollEnabled) {
            this.asyncTaskPollEnabled = asyncTaskPollEnabled;
        }

        public int getAsyncTaskPollIntervalSeconds() {
            return asyncTaskPollIntervalSeconds;
        }

        public void setAsyncTaskPollIntervalSeconds(int asyncTaskPollIntervalSeconds) {
            this.asyncTaskPollIntervalSeconds = asyncTaskPollIntervalSeconds;
        }

        public int getAsyncTaskPollQueryLimit() {
            return asyncTaskPollQueryLimit;
        }

        public void setAsyncTaskPollQueryLimit(int asyncTaskPollQueryLimit) {
            this.asyncTaskPollQueryLimit = asyncTaskPollQueryLimit;
        }

        public int getAsyncTaskTimeoutMinutes() {
            return asyncTaskTimeoutMinutes;
        }

        public void setAsyncTaskTimeoutMinutes(int asyncTaskTimeoutMinutes) {
            this.asyncTaskTimeoutMinutes = asyncTaskTimeoutMinutes;
        }
    }
    /**
     * Web/API 路由限流配置
     * 对应 Go common/init.go 中的环境变量默认值
     */
    public static class RateLimit {

        /** API 全局 IP 限流是否启用 */
        private boolean globalApiEnabled = true;

        /** API 全局窗口内最大请求数，默认 360 */
        private int globalApiMaxRequests = 360;

        /** API 全局窗口秒数，默认 180 */
        private int globalApiDurationSeconds = 180;

        /** 关键操作 IP 限流是否启用 */
        private boolean criticalEnabled = true;

        /** 关键操作窗口内最大请求数，默认 20 */
        private int criticalMaxRequests = 20;

        /** 关键操作窗口秒数，默认 1200 */
        private int criticalDurationSeconds = 1200;

        /** 搜索接口用户级限流是否启用 */
        private boolean searchEnabled = true;

        /** 搜索接口窗口内最大请求数，默认 10 */
        private int searchMaxRequests = 10;

        /** 搜索接口窗口秒数，默认 60 */
        private int searchDurationSeconds = 60;

        public boolean isGlobalApiEnabled() {
            return globalApiEnabled;
        }

        public void setGlobalApiEnabled(boolean globalApiEnabled) {
            this.globalApiEnabled = globalApiEnabled;
        }

        public int getGlobalApiMaxRequests() {
            return globalApiMaxRequests;
        }

        public void setGlobalApiMaxRequests(int globalApiMaxRequests) {
            this.globalApiMaxRequests = globalApiMaxRequests;
        }

        public int getGlobalApiDurationSeconds() {
            return globalApiDurationSeconds;
        }

        public void setGlobalApiDurationSeconds(int globalApiDurationSeconds) {
            this.globalApiDurationSeconds = globalApiDurationSeconds;
        }

        public boolean isCriticalEnabled() {
            return criticalEnabled;
        }

        public void setCriticalEnabled(boolean criticalEnabled) {
            this.criticalEnabled = criticalEnabled;
        }

        public int getCriticalMaxRequests() {
            return criticalMaxRequests;
        }

        public void setCriticalMaxRequests(int criticalMaxRequests) {
            this.criticalMaxRequests = criticalMaxRequests;
        }

        public int getCriticalDurationSeconds() {
            return criticalDurationSeconds;
        }

        public void setCriticalDurationSeconds(int criticalDurationSeconds) {
            this.criticalDurationSeconds = criticalDurationSeconds;
        }

        public boolean isSearchEnabled() {
            return searchEnabled;
        }

        public void setSearchEnabled(boolean searchEnabled) {
            this.searchEnabled = searchEnabled;
        }

        public int getSearchMaxRequests() {
            return searchMaxRequests;
        }

        public void setSearchMaxRequests(int searchMaxRequests) {
            this.searchMaxRequests = searchMaxRequests;
        }

        public int getSearchDurationSeconds() {
            return searchDurationSeconds;
        }

        public void setSearchDurationSeconds(int searchDurationSeconds) {
            this.searchDurationSeconds = searchDurationSeconds;
        }
    }

    /**
     * 安全边界配置
     * 对应 Go common/request_body_limit.go 的匿名请求体限制
     */
    public static class Security {

        /** 匿名请求体上限（KB），负数回退默认值，零表示不限制 */
        private int anonymousRequestBodyLimitKb = 512;

        public int getAnonymousRequestBodyLimitKb() {
            return anonymousRequestBodyLimitKb;
        }

        public void setAnonymousRequestBodyLimitKb(int anonymousRequestBodyLimitKb) {
            this.anonymousRequestBodyLimitKb = anonymousRequestBodyLimitKb;
        }
    }
}
