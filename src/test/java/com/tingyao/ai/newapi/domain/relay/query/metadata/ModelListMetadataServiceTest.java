package com.tingyao.ai.newapi.domain.relay.query.metadata;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.AbilityEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.entity.ModelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import com.tingyao.ai.newapi.web.dto.relay.OpenAiModelView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ModelListMetadataServiceTest {

    private final AbilityRepository abilityRepository = mock(AbilityRepository.class);
    private final ChannelRepository channelRepository = mock(ChannelRepository.class);
    private final ModelRepository modelRepository = mock(ModelRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ChannelModelMetadataResolver channelModelMetadataResolver =
            new ChannelModelMetadataResolver(objectMapper);
    private final ModelListMetadataService metadataService = new ModelListMetadataService(
            abilityRepository,
            channelRepository,
            modelRepository,
            channelModelMetadataResolver,
            objectMapper
    );

    @Test
    void usesPreferredEnabledChannelAndMergesAllEndpointTypes() {
        AbilityEntity disabledHighPriority = ability("default", "shared-model", 1, 100L, 100);
        AbilityEntity anthropicAbility = ability("default", "shared-model", 2, 20L, 10);
        AbilityEntity geminiAbility = ability("vip", "shared-model", 3, 10L, 50);

        ChannelEntity disabledChannel = channel(1, 14, ChannelConstants.STATUS_AUTO_DISABLED);
        ChannelEntity anthropicChannel = channel(2, 14, ChannelConstants.STATUS_ENABLED);
        ChannelEntity geminiChannel = channel(3, 24, ChannelConstants.STATUS_ENABLED);

        when(abilityRepository.listEnabled()).thenReturn(List.of(
                disabledHighPriority,
                anthropicAbility,
                geminiAbility
        ));
        when(channelRepository.listByIds(anyCollection())).thenReturn(List.of(
                disabledChannel,
                anthropicChannel,
                geminiChannel
        ));
        when(modelRepository.listMetadata()).thenReturn(List.of());

        OpenAiModelView modelView = metadataService.buildModelViews(
                List.of("shared-model"),
                List.of("default", "vip")
        ).getFirst();

        assertThat(modelView.getOwnedBy()).isEqualTo("claude");
        assertThat(modelView.getSupportedEndpointTypes())
                .containsExactly("anthropic", "openai", "gemini");
    }

    @Test
    void usesGoDefaultsAndAppendsCustomModelEndpoints() {
        ModelEntity modelEntity = new ModelEntity();
        modelEntity.setModelName("custom-model");
        modelEntity.setNameRule(0);
        modelEntity.setCreatedTime(1L);
        modelEntity.setEndpoints("""
                {
                  "custom-endpoint":{"path":"/v1/custom"},
                  "ignored":false,
                  "legacy":"/v1/legacy"
                }
                """);

        when(abilityRepository.listEnabled()).thenReturn(List.of());
        when(channelRepository.listByIds(anyCollection())).thenReturn(List.of());
        when(modelRepository.listMetadata()).thenReturn(List.of(modelEntity));

        OpenAiModelView modelView = metadataService.buildModelViews(
                List.of("custom-model"),
                List.of("default")
        ).getFirst();

        assertThat(modelView.getObject()).isEqualTo("model");
        assertThat(modelView.getCreated()).isEqualTo(1_626_777_600L);
        assertThat(modelView.getOwnedBy()).isEqualTo("custom");
        assertThat(modelView.getSupportedEndpointTypes())
                .containsExactly("custom-endpoint", "legacy");
    }

    @Test
    void doesNotResolveOwnerWhenAutoGroupHasNoAvailableGroups() {
        AbilityEntity abilityEntity = ability("default", "gpt-5", 1, 10L, 10);
        ChannelEntity channelEntity = channel(1, 1, ChannelConstants.STATUS_ENABLED);
        when(abilityRepository.listEnabled()).thenReturn(List.of(abilityEntity));
        when(channelRepository.listByIds(anyCollection())).thenReturn(List.of(channelEntity));
        when(modelRepository.listMetadata()).thenReturn(List.of());

        OpenAiModelView modelView = metadataService.buildModelViews(
                List.of("gpt-5"),
                List.of()
        ).getFirst();

        assertThat(modelView.getOwnedBy()).isEqualTo("custom");
    }

    @Test
    void appliesMetadataNameRulesWithoutFilteringDisabledMetadata() {
        ModelEntity exactEntity = model("gpt-special", 0, 0, "exact-endpoint");
        ModelEntity prefixEntity = model("gpt-", 1, 0, "prefix-endpoint");
        ModelEntity containsEntity = model("special", 2, 0, "contains-endpoint");
        ModelEntity suffixEntity = model("-latest", 3, 0, "suffix-endpoint");
        when(abilityRepository.listEnabled()).thenReturn(List.of());
        when(channelRepository.listByIds(anyCollection())).thenReturn(List.of());
        when(modelRepository.listMetadata()).thenReturn(List.of(
                prefixEntity,
                containsEntity,
                suffixEntity,
                exactEntity
        ));

        List<OpenAiModelView> modelViews = metadataService.buildModelViews(
                List.of("gpt-special", "gpt-other", "vendor-special-model", "model-latest"),
                List.of("default")
        );

        assertThat(modelViews.get(0).getSupportedEndpointTypes()).containsExactly("exact-endpoint");
        assertThat(modelViews.get(1).getSupportedEndpointTypes()).containsExactly("prefix-endpoint");
        assertThat(modelViews.get(2).getSupportedEndpointTypes()).containsExactly("contains-endpoint");
        assertThat(modelViews.get(3).getSupportedEndpointTypes()).containsExactly("suffix-endpoint");
    }

    private AbilityEntity ability(String group, String model, int channelId, long priority, int weight) {
        AbilityEntity abilityEntity = new AbilityEntity();
        abilityEntity.setAbilityGroup(group);
        abilityEntity.setModel(model);
        abilityEntity.setChannelId(channelId);
        abilityEntity.setPriority(priority);
        abilityEntity.setWeight(weight);
        return abilityEntity;
    }

    private ChannelEntity channel(int id, int type, int status) {
        ChannelEntity channelEntity = new ChannelEntity();
        channelEntity.setId(id);
        channelEntity.setType(type);
        channelEntity.setStatus(status);
        return channelEntity;
    }

    private ModelEntity model(String modelName, int nameRule, int status, String endpointType) {
        ModelEntity modelEntity = new ModelEntity();
        modelEntity.setModelName(modelName);
        modelEntity.setNameRule(nameRule);
        modelEntity.setStatus(status);
        modelEntity.setEndpoints("{\"" + endpointType + "\":\"/v1/custom\"}");
        return modelEntity;
    }
}
