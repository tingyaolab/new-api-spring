package com.tingyao.ai.newapi.domain.channel.disable;

/**
 * 渠道自动禁用上下文
 * 对齐 Go types.ChannelError（ChannelId/ChannelType/ChannelName/IsMultiKey/AutoBan/UsingKey）
 * + 携带触发本次判定的错误快照（statusCode/errorType/message/skipRetry）
 */
public final class ChannelDisableContext {

    private final Integer channelId;
    private final Integer channelType;
    private final String channelName;
    private final boolean multiKey;
    private final boolean autoBan;
    private final String usingKey;
    private final Integer upstreamStatusCode;
    private final String upstreamErrorType;
    private final String errorMessage;
    private final boolean skipRetry;

    private ChannelDisableContext(Builder builder) {
        this.channelId = builder.channelId;
        this.channelType = builder.channelType;
        this.channelName = builder.channelName;
        this.multiKey = builder.multiKey;
        this.autoBan = builder.autoBan;
        this.usingKey = builder.usingKey;
        this.upstreamStatusCode = builder.upstreamStatusCode;
        this.upstreamErrorType = builder.upstreamErrorType;
        this.errorMessage = builder.errorMessage;
        this.skipRetry = builder.skipRetry;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Integer getChannelId() {
        return channelId;
    }

    public Integer getChannelType() {
        return channelType;
    }

    public String getChannelName() {
        return channelName;
    }

    public boolean isMultiKey() {
        return multiKey;
    }

    public boolean isAutoBan() {
        return autoBan;
    }

    public String getUsingKey() {
        return usingKey;
    }

    public Integer getUpstreamStatusCode() {
        return upstreamStatusCode;
    }

    public String getUpstreamErrorType() {
        return upstreamErrorType;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public boolean isSkipRetry() {
        return skipRetry;
    }

    public static final class Builder {

        private Integer channelId;
        private Integer channelType;
        private String channelName;
        private boolean multiKey;
        private boolean autoBan;
        private String usingKey;
        private Integer upstreamStatusCode;
        private String upstreamErrorType;
        private String errorMessage;
        private boolean skipRetry;

        public Builder channelId(Integer channelId) {
            this.channelId = channelId;
            return this;
        }

        public Builder channelType(Integer channelType) {
            this.channelType = channelType;
            return this;
        }

        public Builder channelName(String channelName) {
            this.channelName = channelName;
            return this;
        }

        public Builder multiKey(boolean multiKey) {
            this.multiKey = multiKey;
            return this;
        }

        public Builder autoBan(boolean autoBan) {
            this.autoBan = autoBan;
            return this;
        }

        public Builder usingKey(String usingKey) {
            this.usingKey = usingKey;
            return this;
        }

        public Builder upstreamStatusCode(Integer upstreamStatusCode) {
            this.upstreamStatusCode = upstreamStatusCode;
            return this;
        }

        public Builder upstreamErrorType(String upstreamErrorType) {
            this.upstreamErrorType = upstreamErrorType;
            return this;
        }

        public Builder errorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
            return this;
        }

        public Builder skipRetry(boolean skipRetry) {
            this.skipRetry = skipRetry;
            return this;
        }

        public ChannelDisableContext build() {
            return new ChannelDisableContext(this);
        }
    }
}
