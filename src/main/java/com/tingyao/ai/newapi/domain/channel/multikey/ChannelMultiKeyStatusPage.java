package com.tingyao.ai.newapi.domain.channel.multikey;

import java.util.List;

/** 多 Key 状态的分页结果。 */
public class ChannelMultiKeyStatusPage {

    private final List<ChannelMultiKeyStatusItem> keys;
    private final int total;
    private final int page;
    private final int pageSize;
    private final int totalPages;
    private final int enabledCount;
    private final int manualDisabledCount;
    private final int autoDisabledCount;

    public ChannelMultiKeyStatusPage(List<ChannelMultiKeyStatusItem> keys,
                                     int total,
                                     int page,
                                     int pageSize,
                                     int totalPages,
                                     int enabledCount,
                                     int manualDisabledCount,
                                     int autoDisabledCount) {
        this.keys = keys;
        this.total = total;
        this.page = page;
        this.pageSize = pageSize;
        this.totalPages = totalPages;
        this.enabledCount = enabledCount;
        this.manualDisabledCount = manualDisabledCount;
        this.autoDisabledCount = autoDisabledCount;
    }

    public List<ChannelMultiKeyStatusItem> getKeys() {
        return keys;
    }

    public int getTotal() {
        return total;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public int getEnabledCount() {
        return enabledCount;
    }

    public int getManualDisabledCount() {
        return manualDisabledCount;
    }

    public int getAutoDisabledCount() {
        return autoDisabledCount;
    }
}
