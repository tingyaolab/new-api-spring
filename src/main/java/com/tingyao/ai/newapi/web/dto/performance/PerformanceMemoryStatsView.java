package com.tingyao.ai.newapi.web.dto.performance;

import com.fasterxml.jackson.annotation.JsonProperty;

public class PerformanceMemoryStatsView {

    /** 当前堆使用量 */
    private final long alloc;

    /** 当前堆提交量 */
    @JsonProperty("total_alloc")
    private final long totalAlloc;

    /** JVM 可用堆上限 */
    private final long sys;

    /** GC 累计次数 */
    @JsonProperty("num_gc")
    private final long numGc;

    /** 当前 JVM 线程数 */
    @JsonProperty("num_goroutine")
    private final int numGoroutine;

    public PerformanceMemoryStatsView(long alloc, long totalAlloc, long sys, long numGc, int numGoroutine) {
        this.alloc = alloc;
        this.totalAlloc = totalAlloc;
        this.sys = sys;
        this.numGc = numGc;
        this.numGoroutine = numGoroutine;
    }

    public long getAlloc() {
        return alloc;
    }

    public long getTotalAlloc() {
        return totalAlloc;
    }

    public long getSys() {
        return sys;
    }

    public long getNumGc() {
        return numGc;
    }

    public int getNumGoroutine() {
        return numGoroutine;
    }
}
