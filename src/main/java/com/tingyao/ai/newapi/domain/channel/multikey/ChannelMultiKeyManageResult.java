package com.tingyao.ai.newapi.domain.channel.multikey;

/** 多 Key 管理动作的结果。 */
public class ChannelMultiKeyManageResult {

    private final boolean success;
    private final String message;
    private final ChannelMultiKeyStatusPage statusPage;
    private final Integer deletedCount;

    private ChannelMultiKeyManageResult(boolean success,
                                        String message,
                                        ChannelMultiKeyStatusPage statusPage,
                                        Integer deletedCount) {
        this.success = success;
        this.message = message;
        this.statusPage = statusPage;
        this.deletedCount = deletedCount;
    }

    public static ChannelMultiKeyManageResult success(String message) {
        return new ChannelMultiKeyManageResult(true, message, null, null);
    }

    public static ChannelMultiKeyManageResult success(ChannelMultiKeyStatusPage statusPage) {
        return new ChannelMultiKeyManageResult(true, "", statusPage, null);
    }

    public static ChannelMultiKeyManageResult deleted(int deletedCount) {
        return new ChannelMultiKeyManageResult(true, "已删除 " + deletedCount + " 个自动禁用的密钥", null, deletedCount);
    }

    public static ChannelMultiKeyManageResult failure(String message) {
        return new ChannelMultiKeyManageResult(false, message, null, null);
    }

    public boolean isSuccess() {
        return success;
    }

    public String getMessage() {
        return message;
    }

    public ChannelMultiKeyStatusPage getStatusPage() {
        return statusPage;
    }

    public Integer getDeletedCount() {
        return deletedCount;
    }
}
