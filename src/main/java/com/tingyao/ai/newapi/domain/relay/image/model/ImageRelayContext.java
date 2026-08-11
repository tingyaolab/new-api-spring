package com.tingyao.ai.newapi.domain.relay.image.model;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideContext;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import java.util.List;
import java.util.Map;

/** 图片 Relay 单次同步调用的路由与鉴权上下文。 */
public class ImageRelayContext implements RelayOverrideContext {

    /** 调用方令牌快照。 */
    private final TokenContext tokenContext;
    /** 已校验的图像请求。 */
    private final ValidatedImageRelayRequest validatedRequest;
    /** 本次请求实际使用的分组。 */
    private final String effectiveGroup;
    /** 客户端请求模型。 */
    private final String requestModel;
    /** 映射后的上游模型。 */
    private final String upstreamModel;
    /** 当前选中的能力和渠道。 */
    private final AbilityEntity selectedAbility;
    private final ChannelEntity selectedChannel;
    /** 当前渠道实际使用的密钥。 */
    private final String usingKey;
    /** 当前渠道是否以多 Key 模式选中了本次密钥。 */
    private final boolean multiKey;
    /** 分发前的渠道亲和性匹配结果。 */
    private final ChannelAffinityPreselectResult affinityPreselect;
    /** 图像请求预扣与结算会话。 */
    private BillingSession billingSession;
    /** 实际执行的参数覆盖审计行。 */
    private List<String> paramOverrideAudit = List.of();

    public ImageRelayContext(TokenContext tokenContext,
                             ValidatedImageRelayRequest validatedRequest,
                             String effectiveGroup,
                             String requestModel,
                             String upstreamModel,
                              AbilityEntity selectedAbility,
                              ChannelEntity selectedChannel,
                              String usingKey) {
        this(tokenContext, validatedRequest, effectiveGroup, requestModel, upstreamModel, selectedAbility,
                selectedChannel, usingKey, false, ChannelAffinityPreselectResult.empty());
    }

    public ImageRelayContext(TokenContext tokenContext,
                             ValidatedImageRelayRequest validatedRequest,
                             String effectiveGroup,
                             String requestModel,
                             String upstreamModel,
                             AbilityEntity selectedAbility,
                             ChannelEntity selectedChannel,
                             String usingKey,
                             boolean multiKey) {
        this(tokenContext, validatedRequest, effectiveGroup, requestModel, upstreamModel, selectedAbility,
                selectedChannel, usingKey, multiKey, ChannelAffinityPreselectResult.empty());
    }

    public ImageRelayContext(TokenContext tokenContext, ValidatedImageRelayRequest validatedRequest,
                             String effectiveGroup, String requestModel, String upstreamModel,
                             AbilityEntity selectedAbility, ChannelEntity selectedChannel, String usingKey,
                             boolean multiKey, ChannelAffinityPreselectResult affinityPreselect) {
        this.tokenContext = tokenContext;
        this.validatedRequest = validatedRequest;
        this.effectiveGroup = effectiveGroup;
        this.requestModel = requestModel;
        this.upstreamModel = upstreamModel;
        this.selectedAbility = selectedAbility;
        this.selectedChannel = selectedChannel;
        this.usingKey = usingKey;
        this.multiKey = multiKey;
        this.affinityPreselect = affinityPreselect == null ? ChannelAffinityPreselectResult.empty() : affinityPreselect;
    }

    public TokenContext getTokenContext() {
        return tokenContext;
    }

    public ValidatedImageRelayRequest getValidatedRequest() {
        return validatedRequest;
    }

    public String getEffectiveGroup() {
        return effectiveGroup;
    }

    @Override
    public String getRequestModel() {
        return requestModel;
    }

    @Override
    public String getUpstreamModel() {
        return upstreamModel;
    }

    public AbilityEntity getSelectedAbility() {
        return selectedAbility;
    }

    @Override
    public ChannelEntity getSelectedChannel() {
        return selectedChannel;
    }

    public String getUsingKey() {
        return usingKey;
    }

    public boolean isMultiKey() {
        return multiKey;
    }

    public ChannelAffinityPreselectResult getAffinityPreselect() { return affinityPreselect; }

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

    @Override
    public String getRequestPath() {
        return validatedRequest.getRequestPath();
    }

    @Override
    public int getRetryIndex() {
        return 0;
    }

    @Override
    public Map<String, String> getRequestHeaders() {
        return validatedRequest.getRequestHeaders();
    }

    @Override
    public Object getParamOverrideTemplate() {
        return null;
    }
}
