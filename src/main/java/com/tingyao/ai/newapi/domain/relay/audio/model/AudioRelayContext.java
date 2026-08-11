package com.tingyao.ai.newapi.domain.relay.audio.model;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.billing.accounting.BillingSession;
import com.tingyao.ai.newapi.domain.channel.affinity.ChannelAffinityPreselectResult;
import com.tingyao.ai.newapi.domain.relay.override.RelayOverrideContext;
import java.util.Map;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
public class AudioRelayContext implements RelayOverrideContext {

    private final TokenContext tokenContext;
    private final ValidatedAudioRelayRequest validatedRequest;
    private final String effectiveGroup;
    private final String requestModel;
    private final String upstreamModel;
    private final AbilityEntity selectedAbility;
    private final ChannelEntity selectedChannel;
    private final String usingKey;
    /** 当前渠道是否以多 Key 模式选中了本次密钥。 */
    private final boolean multiKey;
    /** 分发前的渠道亲和性匹配结果。 */
    private final ChannelAffinityPreselectResult affinityPreselect;
    private BillingSession billingSession;

    public AudioRelayContext(TokenContext tokenContext,
                             ValidatedAudioRelayRequest validatedRequest,
                             String effectiveGroup,
                             String requestModel,
                             String upstreamModel,
                             AbilityEntity selectedAbility,
                             ChannelEntity selectedChannel) {
        this.tokenContext = tokenContext;
        this.validatedRequest = validatedRequest;
        this.effectiveGroup = effectiveGroup;
        this.requestModel = requestModel;
        this.upstreamModel = upstreamModel;
        this.selectedAbility = selectedAbility;
        this.selectedChannel = selectedChannel;
        this.usingKey = null;
        this.multiKey = false;
        this.affinityPreselect = ChannelAffinityPreselectResult.empty();
    }

    public AudioRelayContext(TokenContext tokenContext, ValidatedAudioRelayRequest validatedRequest, String effectiveGroup,
                              String requestModel, String upstreamModel, AbilityEntity selectedAbility,
                              ChannelEntity selectedChannel, String usingKey) {
        this(tokenContext, validatedRequest, effectiveGroup, requestModel, upstreamModel, selectedAbility,
                selectedChannel, usingKey, false, ChannelAffinityPreselectResult.empty());
    }

    public AudioRelayContext(TokenContext tokenContext, ValidatedAudioRelayRequest validatedRequest, String effectiveGroup,
                             String requestModel, String upstreamModel, AbilityEntity selectedAbility,
                             ChannelEntity selectedChannel, String usingKey, boolean multiKey) {
        this(tokenContext, validatedRequest, effectiveGroup, requestModel, upstreamModel, selectedAbility,
                selectedChannel, usingKey, multiKey, ChannelAffinityPreselectResult.empty());
    }

    public AudioRelayContext(TokenContext tokenContext, ValidatedAudioRelayRequest validatedRequest, String effectiveGroup,
                             String requestModel, String upstreamModel, AbilityEntity selectedAbility,
                             ChannelEntity selectedChannel, String usingKey, boolean multiKey,
                             ChannelAffinityPreselectResult affinityPreselect) {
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

    public ValidatedAudioRelayRequest getValidatedRequest() {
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

    public AbilityEntity getSelectedAbility() {
        return selectedAbility;
    }

    public ChannelEntity getSelectedChannel() {
        return selectedChannel;
    }
    public String getUsingKey() { return usingKey; }

    public boolean isMultiKey() { return multiKey; }

    public ChannelAffinityPreselectResult getAffinityPreselect() { return affinityPreselect; }

    @Override
    public String getRequestPath() {
        return switch (validatedRequest.getRelayMode()) {
            case SPEECH -> "/v1/audio/speech";
            case TRANSCRIPTION -> "/v1/audio/transcriptions";
            case TRANSLATION -> "/v1/audio/translations";
        };
    }

    @Override
    public int getRetryIndex() { return 0; }

    @Override
    public Map<String, String> getRequestHeaders() { return validatedRequest.getRequestHeaders(); }

    @Override
    public Object getParamOverrideTemplate() { return null; }

    public BillingSession getBillingSession() {
        return billingSession;
    }

    public void setBillingSession(BillingSession billingSession) {
        this.billingSession = billingSession;
    }
}
