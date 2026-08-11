package com.tingyao.ai.newapi.domain.channel.multikey;

/** 一次渠道请求选中的密钥，仅在运行时上下文中保存，不写日志。 */
public final class ChannelKeySelection {

    private final String key;
    /** 原始列表中的索引，用于日志与状态映射，不能作为密钥展示。 */
    private final int keyIndex;
    private final boolean multiKey;

    public ChannelKeySelection(String key, int keyIndex, boolean multiKey) {
        this.key = key;
        this.keyIndex = keyIndex;
        this.multiKey = multiKey;
    }

    public String getKey() { return key; }
    public int getKeyIndex() { return keyIndex; }
    public boolean isMultiKey() { return multiKey; }
}
