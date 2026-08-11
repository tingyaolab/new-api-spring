package com.tingyao.ai.newapi.domain.relay.common;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.util.List;

/** 单次文本 Relay 尝试的选路、计费和运行时副作用上下文。 */
public class RelayContext implements RelayOverrideContext {

    /** 调用方令牌快照。 */
    private final TokenContext tokenContext;
    /** 已完成入口校验的请求。 */
    private final ValidatedRelayChatRequest validatedRequest;
    /** 本次请求实际使用的分组。 */
    private final String effectiveGroup;
    /** 客户端请求模型。 */
    private final String requestModel;
    /** 映射后的上游模型。 */
    private final String upstreamModel;
    /** 当前渠道尝试序号。 */
    private final int retryIndex;
    /** 选中的模型能力。 */
    private final AbilityEntity selectedAbility;
    /** 当前尝试使用的渠道。 */
    private final ChannelEntity selectedChannel;
    /** 亲和性预选结果，未命中时为 empty，供成功路径写入使用 */
    private final ChannelAffinityPreselectResult affinityPreselect;
    /** 本次请求选中的渠道密钥，仅供上游调用和 key 级治理使用。 */
    private final String usingKey;
    private final int multiKeyIndex;
    private final boolean multiKey;
    /** 本次尝试的计费会话。 */
    private BillingSession billingSession;
    /** 实际执行的参数覆盖审计行。 */
    private List<String> paramOverrideAudit = List.of();

    public RelayContext(TokenContext tokenContext,
                        ValidatedRelayChatRequest validatedRequest,
                        String effectiveGroup,
                        String requestModel,
                        String upstreamModel,
                        int retryIndex,
                        AbilityEntity selectedAbility,
                        ChannelEntity selectedChannel) {
        this(tokenContext, validatedRequest, effectiveGroup, requestModel, upstreamModel,
                retryIndex, selectedAbility, selectedChannel, ChannelAffinityPreselectResult.empty());
    }

    public RelayContext(TokenContext tokenContext,
                        ValidatedRelayChatRequest validatedRequest,
                        String effectiveGroup,
                        String requestModel,
                        String upstreamModel,
                        int retryIndex,
                        AbilityEntity selectedAbility,
                        ChannelEntity selectedChannel,
                        ChannelAffinityPreselectResult affinityPreselect) {
        this.tokenContext = tokenContext;
        this.validatedRequest = validatedRequest;
        this.effectiveGroup = effectiveGroup;
        this.requestModel = requestModel;
        this.upstreamModel = upstreamModel;
        this.retryIndex = retryIndex;
        this.selectedAbility = selectedAbility;
        this.selectedChannel = selectedChannel;
        this.affinityPreselect = affinityPreselect == null
                ? ChannelAffinityPreselectResult.empty()
                : affinityPreselect;
        this.usingKey = null;
        this.multiKeyIndex = 0;
        this.multiKey = false;
    }

    public RelayContext(TokenContext tokenContext, ValidatedRelayChatRequest validatedRequest, String effectiveGroup,
                        String requestModel, String upstreamModel, int retryIndex, AbilityEntity selectedAbility,
                        ChannelEntity selectedChannel, ChannelAffinityPreselectResult affinityPreselect,
                        String usingKey, int multiKeyIndex, boolean multiKey) {
        this.tokenContext = tokenContext;
        this.validatedRequest = validatedRequest;
        this.effectiveGroup = effectiveGroup;
        this.requestModel = requestModel;
        this.upstreamModel = upstreamModel;
        this.retryIndex = retryIndex;
        this.selectedAbility = selectedAbility;
        this.selectedChannel = selectedChannel;
        this.affinityPreselect = affinityPreselect == null ? ChannelAffinityPreselectResult.empty() : affinityPreselect;
        this.usingKey = usingKey;
        this.multiKeyIndex = multiKeyIndex;
        this.multiKey = multiKey;
    }

    public TokenContext getTokenContext() {
        return tokenContext;
    }

    public ValidatedRelayChatRequest getValidatedRequest() {
        return validatedRequest;
    }

    public String getEffectiveGroup() {
        return effectiveGroup;
    }

    public String getRequestModel() {
        return requestModel;
    }

    public String getUpstreamModel() {
        return upstreamModel;
    }

    public int getRetryIndex() {
        return retryIndex;
    }

    public AbilityEntity getSelectedAbility() {
        return selectedAbility;
    }

    public ChannelEntity getSelectedChannel() {
        return selectedChannel;
    }

    public ChannelAffinityPreselectResult getAffinityPreselect() {
        return affinityPreselect;
    }
    public String getUsingKey() { return usingKey; }
    public int getMultiKeyIndex() { return multiKeyIndex; }
    public boolean isMultiKey() { return multiKey; }

    /** 本次请求冻结的计费会话，仅在同一次 Relay 生命周期内传递。 */
    public BillingSession getBillingSession() {
        return billingSession;
    }

    public void setBillingSession(BillingSession billingSession) {
        this.billingSession = billingSession;
    }

    public List<String> getParamOverrideAudit() {
        return paramOverrideAudit;
    }

    @Override
    public void setParamOverrideAudit(List<String> auditLines) {
        this.paramOverrideAudit = auditLines == null ? List.of() : List.copyOf(auditLines);
    }

    public RelayContext withAffinityPreselect(ChannelAffinityPreselectResult affinityPreselect) {
        return new RelayContext(
                tokenContext,
                validatedRequest,
                effectiveGroup,
                requestModel,
                upstreamModel,
                retryIndex,
                selectedAbility,
                selectedChannel,
                affinityPreselect,
                usingKey,
                multiKeyIndex,
                multiKey
        );
    }

    @Override
    public String getRequestPath() {
        return validatedRequest.getRequestPath();
    }

    @Override
    public java.util.Map<String, String> getRequestHeaders() {
        return validatedRequest.getRequestHeaders();
    }

    @Override
    public Object getParamOverrideTemplate() {
        return affinityPreselect.getParamOverrideTemplate();
    }
}
