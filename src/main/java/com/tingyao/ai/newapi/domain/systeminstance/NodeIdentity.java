package com.tingyao.ai.newapi.domain.systeminstance;

/**
 * 节点身份解析结果
 */
class NodeIdentity {

    private final String name;
    private final String source;
    private final boolean manuallyConfigured;
    private final boolean shouldConfigureManually;

    NodeIdentity(String name, String source, boolean manuallyConfigured, boolean shouldConfigureManually) {
        this.name = name;
        this.source = source;
        this.manuallyConfigured = manuallyConfigured;
        this.shouldConfigureManually = shouldConfigureManually;
    }

    String name() {
        return name;
    }

    String source() {
        return source;
    }

    boolean manuallyConfigured() {
        return manuallyConfigured;
    }

    boolean shouldConfigureManually() {
        return shouldConfigureManually;
    }
}
