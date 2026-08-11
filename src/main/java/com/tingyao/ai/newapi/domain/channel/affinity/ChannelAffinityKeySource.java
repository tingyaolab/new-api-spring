package com.tingyao.ai.newapi.domain.channel.affinity;

/**
 * 亲和性 key 来源，对齐 Go ChannelAffinityKeySource
 * 支持 gjson、context_int、context_string 与 request_header。
 */
public class ChannelAffinityKeySource {

    /** key 来源类型 */
    private String type;

    /** context 或 header 键名 */
    private String key;

    /** gjson 路径，例如 "prompt_cache_key" 或 "metadata.user_id" */
    private String path;

    public ChannelAffinityKeySource() {
    }

    public ChannelAffinityKeySource(String type, String key, String path) {
        this.type = type;
        this.key = key;
        this.path = path;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }
}
