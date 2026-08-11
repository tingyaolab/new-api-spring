package com.tingyao.ai.newapi.domain.relay.query;

import com.tingyao.ai.newapi.common.context.TokenContext;
import com.tingyao.ai.newapi.domain.relay.query.metadata.ModelListMetadataService;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RelayModelQueryServiceTest {

    private final AbilityRepository abilityRepository = mock(AbilityRepository.class);
    private final ChannelRepository channelRepository = mock(ChannelRepository.class);
    private final ModelRepository modelRepository = mock(ModelRepository.class);
    private final ModelListGroupResolver modelListGroupResolver = mock(ModelListGroupResolver.class);
    private final ModelListVisibilityService modelListVisibilityService = mock(ModelListVisibilityService.class);
    private final ModelListMetadataService modelListMetadataService = mock(ModelListMetadataService.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RelayModelQueryService relayModelQueryService = new RelayModelQueryService(
            abilityRepository,
            channelRepository,
            modelRepository,
            modelListGroupResolver,
            modelListVisibilityService,
            modelListMetadataService,
            userRepository
    );

    @Test
    void listModelViewsUsesAvailableModels() {
        AbilityEntity ability = new AbilityEntity();
        ability.setChannelId(7);
        ability.setModel("gemini-2.0-flash");

        when(abilityRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelListGroupResolver.resolveOwnerGroups(any(TokenContext.class))).thenReturn(List.of("default"));
        when(abilityRepository.listEnabledByGroup("default")).thenReturn(List.of(ability));
        when(channelRepository.listEnabledChannelIds(List.of(7))).thenReturn(Set.of(7));
        when(abilityRepository.listDistinctModelsByGroupAndChannelIds("default", Set.of(7)))
                .thenReturn(List.of("gemini-2.0-flash"));
        when(modelListVisibilityService.filterVisibleModels(any(TokenContext.class), anyList()))
                .thenReturn(List.of("gemini-2.0-flash"));

        when(modelListMetadataService.buildModelViews(List.of("gemini-2.0-flash"), List.of("default")))
                .thenReturn(List.of(new OpenAiModelView(
                        "gemini-2.0-flash", "model", 1_626_777_600L, "google", List.of("gemini")
                )));

        List<OpenAiModelView> response = relayModelQueryService.listModelViews(tokenContext());

        assertThat(response).extracting(OpenAiModelView::getId).containsExactly("gemini-2.0-flash");
    }

    @Test
    void listModelViewsMergesAutoGroupsInConfiguredOrderAndDeduplicatesModels() {
        AbilityEntity vipAbility = ability(7, "shared-model");
        AbilityEntity defaultAbility = ability(8, "default-model");

        when(abilityRepository.isPersistenceAvailable()).thenReturn(true);
        when(channelRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelListGroupResolver.resolveOwnerGroups(any(TokenContext.class))).thenReturn(List.of("vip", "default"));
        when(abilityRepository.listEnabledByGroup("vip")).thenReturn(List.of(vipAbility));
        when(abilityRepository.listEnabledByGroup("default")).thenReturn(List.of(defaultAbility));
        when(channelRepository.listEnabledChannelIds(List.of(7))).thenReturn(Set.of(7));
        when(channelRepository.listEnabledChannelIds(List.of(8))).thenReturn(Set.of(8));
        when(abilityRepository.listDistinctModelsByGroupAndChannelIds("vip", Set.of(7)))
                .thenReturn(List.of("vip-model", "shared-model"));
        when(abilityRepository.listDistinctModelsByGroupAndChannelIds("default", Set.of(8)))
                .thenReturn(List.of("default-model", "shared-model"));
        when(modelListVisibilityService.filterVisibleModels(any(TokenContext.class), anyList()))
                .thenReturn(List.of("vip-model", "shared-model", "default-model"));

        List<String> modelNames = List.of("vip-model", "shared-model", "default-model");
        when(modelListMetadataService.buildModelViews(modelNames, List.of("vip", "default")))
                .thenReturn(modelNames.stream()
                        .map(name -> new OpenAiModelView(name, "model", 1_626_777_600L, "custom", List.of()))
                        .toList());

        List<OpenAiModelView> response = relayModelQueryService.listModelViews(tokenContext());

        assertThat(response).extracting(OpenAiModelView::getId)
                .containsExactly("vip-model", "shared-model", "default-model");
    }

    private AbilityEntity ability(int channelId, String modelName) {
        AbilityEntity ability = new AbilityEntity();
        ability.setChannelId(channelId);
        ability.setModel(modelName);
        return ability;
    }

    private TokenContext tokenContext() {
        return new TokenContext(
                10,
                1,
                "gemini-list-token",
                1000,
                0,
                false,
                false,
                "",
                "default",
                false,
                null,
                -1L,
                false
        );
    }
}
