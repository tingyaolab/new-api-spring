package com.tingyao.ai.newapi.domain.perf.management.model;

/** 系统性能断路结果，拒绝时携带原因码和资源阈值快照。 */
public class SystemPerformanceCheckResult {

    /** 是否允许继续处理。 */
    private final boolean allowed;
    /** Go 兼容错误码。 */
    private final String reasonCode;
    /** 当前资源使用率。 */
    private final double currentUsage;
    /** 配置的断路阈值。 */
    private final int threshold;

    private SystemPerformanceCheckResult(boolean allowed, String reasonCode,
                                         double currentUsage, int threshold) {
        this.allowed = allowed;
        this.reasonCode = reasonCode;
        this.currentUsage = currentUsage;
        this.threshold = threshold;
    }

    public static SystemPerformanceCheckResult allowed() {
        return new SystemPerformanceCheckResult(true, null, 0.0D, 0);
    }

    public static SystemPerformanceCheckResult rejected(String reasonCode,
                                                        double currentUsage,
                                                        int threshold) {
        return new SystemPerformanceCheckResult(false, reasonCode, currentUsage, threshold);
    }

    public boolean isAllowed() {
        return allowed;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public double getCurrentUsage() {
        return currentUsage;
    }

    public int getThreshold() {
        return threshold;
    }
}
