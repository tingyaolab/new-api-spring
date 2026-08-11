package com.tingyao.ai.newapi.web.dto.perf;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;

public class LogFileInfoView {

    /** 文件名 */
    private final String name;
    private final long size;

    /** 修改时间 */
    @JsonProperty("mod_time")
    private final Instant modTime;

    public LogFileInfoView(String name, long size, Instant modTime) {
        this.name = name;
        this.size = size;
        this.modTime = modTime;
    }

    public String getName() {
        return name;
    }

    public long getSize() {
        return size;
    }

    public Instant getModTime() {
        return modTime;
    }
}
