package com.tingyao.ai.newapi.domain.billing.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/** 描述一次额度转换饱和事件，仅供服务端审计使用。 */
public class QuotaClamp {

    public static final String OVERFLOW = "overflow";
    public static final String UNDERFLOW = "underflow";

    private final String operation;
    private final String kind;
    private final BigDecimal original;
    private final int clamped;

    public QuotaClamp(String operation, String kind, BigDecimal original, int clamped) {
        this.operation = operation;
        this.kind = kind;
        this.original = original;
        this.clamped = clamped;
    }

    public String getOperation() {
        return operation;
    }

    public String getKind() {
        return kind;
    }

    public BigDecimal getOriginal() {
        return original;
    }

    public int getClamped() {
        return clamped;
    }

    public Map<String, Object> toAuditMap() {
        Map<String, Object> audit = new LinkedHashMap<>();
        audit.put("op", operation);
        audit.put("kind", kind);
        audit.put("original", original);
        audit.put("clamped", clamped);
        return audit;
    }
}
