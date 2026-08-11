package com.tingyao.ai.newapi.bootstrap.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "newapi.log-store.clickhouse")
public class ClickHouseLogProperties {

    /** 独立日志库地址；空值表示继续使用 MySQL */
    private String url = "";

    /** ClickHouse 用户名 */
    private String username = "";

    /** ClickHouse 密码 */
    private String password = "";

    /** 日志保留天数；非正数表示无 TTL */
    private int ttlDays;

    /** 连接池最小空闲数 */
    private int minimumIdle = 2;

    /** 连接池最大连接数 */
    private int maximumPoolSize = 20;

    /** 获取连接超时毫秒数 */
    private long connectionTimeoutMillis = 30_000L;

    /** 连接最大存活毫秒数 */
    private long maximumLifetimeMillis = 60_000L;

    /** 单次查询超时秒数 */
    private int queryTimeoutSeconds = 30;

    public boolean isConfigured() {
        return url != null && !url.isBlank();
    }

    public int normalizedTtlDays() {
        return Math.max(ttlDays, 0);
    }
}
