package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class DiskSpaceInfoView {

    /** 磁盘总空间 */
    private final long total;

    /** 磁盘可用空间 */
    private final long free;

    /** 磁盘已用空间 */
    private final long used;

    /** 磁盘使用率 */
    @JsonProperty("used_percent")
    private final double usedPercent;

    public DiskSpaceInfoView(long total, long free, long used, double usedPercent) {
        this.total = total;
        this.free = free;
        this.used = used;
        this.usedPercent = usedPercent;
    }

    public long getTotal() {
        return total;
    }

    public long getFree() {
        return free;
    }

    public long getUsed() {
        return used;
    }

    public double getUsedPercent() {
        return usedPercent;
    }
}
