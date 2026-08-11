package com.tingyao.ai.newapi.domain.log;

public class LogStatResult {

    /** 消费额度合计 */
    private Integer quota;

    /** 最近一分钟请求数 */
    private Integer rpm;

    /** 最近一分钟 token 数 */
    private Integer tpm;

    public Integer getQuota() {
        return quota;
    }

    public void setQuota(Integer quota) {
        this.quota = quota;
    }

    public Integer getRpm() {
        return rpm;
    }

    public void setRpm(Integer rpm) {
        this.rpm = rpm;
    }

    public Integer getTpm() {
        return tpm;
    }

    public void setTpm(Integer tpm) {
        this.tpm = tpm;
    }
}
