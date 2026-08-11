package com.tingyao.ai.newapi.domain.billing.query;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.calculation.BillingRatioService;
import com.tingyao.ai.newapi.domain.billing.model.PricingRatioSnapshot;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ModelListMetadataService;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ChannelModelMetadataResolver;
import com.tingyao.ai.newapi.domain.relay.route.AutoGroupResolver;
import com.tingyao.ai.newapi.domain.relay.route.UserUsableGroupResolver;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.VendorRepository;
import com.tingyao.ai.newapi.web.dto.billing.PricingResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PricingQueryServiceTest {

    @Test
    void getPricingFiltersGroupsKeepsAllAndPrunesRatios() {
        AbilityRepository abilityRepository = mock(AbilityRepository.class);
        ChannelRepository channelRepository = mock(ChannelRepository.class);
        VendorRepository vendorRepository = mock(VendorRepository.class);
        ModelListMetadataService metadataService = mock(ModelListMetadataService.class);
        ChannelModelMetadataResolver metadataResolver = mock(ChannelModelMetadataResolver.class);
        BillingRatioService ratioService = mock(BillingRatioService.class);
        UserUsableGroupResolver usableGroupResolver = mock(UserUsableGroupResolver.class);
        AutoGroupResolver autoGroupResolver = mock(AutoGroupResolver.class);

        when(abilityRepository.listEnabled()).thenReturn(List.of(
                ability("public-model", "all", 1),
                ability("default-model", "default", 1),
                ability("vip-model", "vip", 1)));
        ChannelEntity channel = new ChannelEntity();
        channel.setId(1);
        channel.setStatus(1);
        when(channelRepository.mapEnabledChannelsByIds(org.mockito.ArgumentMatchers.anyCollection()))
                .thenReturn(Map.of(1, channel));
        when(metadataService.resolveModelEntityMap(anyList())).thenReturn(Map.of());
        when(metadataResolver.resolveEndpointTypes(channel, "public-model")).thenReturn(List.of("openai"));
        when(metadataResolver.resolveEndpointTypes(channel, "default-model")).thenReturn(List.of("openai"));
        when(metadataResolver.resolveEndpointTypes(channel, "vip-model")).thenReturn(List.of("openai"));
        when(usableGroupResolver.resolve("member")).thenReturn(Map.of("default", "默认分组"));
        when(autoGroupResolver.resolveForUser("member")).thenReturn(List.of("default"));
        when(ratioService.resolvePricingRatio(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(new PricingRatioSnapshot(0, BigDecimal.ONE, BigDecimal.ZERO,
                        BigDecimal.ONE, null, null, null, null, null, null, null));
        when(ratioService.resolveGroupRatios("member"))
                .thenReturn(new java.util.LinkedHashMap<>(Map.of("default", BigDecimal.ONE, "vip", new BigDecimal("0.8"))));
        when(vendorRepository.listMetadata()).thenReturn(List.of());

        PricingQueryService service = new PricingQueryService(
                abilityRepository, channelRepository, vendorRepository, metadataService, metadataResolver, ratioService,
                usableGroupResolver, autoGroupResolver, new ObjectMapper());

        PricingResponse response = service.getPricing("member");

        assertThat(response.getData()).extracting(item -> item.getModelName())
                .containsExactly("public-model", "default-model");
        assertThat(response.getGroupRatio()).containsOnlyKeys("default");
        assertThat(response.getUsableGroup()).containsEntry("default", "默认分组");
        assertThat(response.getAutoGroups()).containsExactly("default");
        assertThat(response.getData().get(0).getPricingVersion()).isNotBlank();
    }

    private AbilityEntity ability(String model, String group, int channelId) {
        AbilityEntity ability = new AbilityEntity();
        ability.setModel(model);
        ability.setAbilityGroup(group);
        ability.setChannelId(channelId);
        return ability;
    }
}
