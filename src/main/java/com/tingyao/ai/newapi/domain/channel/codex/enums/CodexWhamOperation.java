package com.tingyao.ai.newapi.domain.channel.codex.enums;

/** Codex WHAM 管理接口的操作类型。 */
public enum CodexWhamOperation {

    /** 读取账户用量。 */
    USAGE("/backend-api/wham/usage", false),

    /** 读取重置额度。 */
    RESET_CREDITS("/backend-api/wham/rate-limit-reset-credits", false),

    /** 消耗一个额度以重置用量窗口。 */
    RESET_USAGE("/backend-api/wham/rate-limit-reset-credits/consume", true);

    private final String path;
    private final boolean post;

    CodexWhamOperation(String path, boolean post) {
        this.path = path;
        this.post = post;
    }

    public String getPath() {
        return path;
    }

    public boolean isPost() {
        return post;
    }
}
