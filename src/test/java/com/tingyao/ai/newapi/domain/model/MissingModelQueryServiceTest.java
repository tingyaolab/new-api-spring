package com.tingyao.ai.newapi.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.AbilityRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.model.repository.ModelRepository;
import java.util.List;
import org.junit.jupiter.api.Test;

class MissingModelQueryServiceTest {

    @Test
    void shouldOnlyReturnEnabledAbilityModelsWithoutMetadata() {
        AbilityRepository abilityRepository = mock(AbilityRepository.class);
        ModelRepository modelRepository = mock(ModelRepository.class);
        when(abilityRepository.isPersistenceAvailable()).thenReturn(true);
        when(modelRepository.isPersistenceAvailable()).thenReturn(true);
        when(abilityRepository.listDistinctEnabledModels()).thenReturn(List.of("gpt-4o", "whisper-1", "gpt-4o"));
        when(modelRepository.listModelNames(List.of("gpt-4o", "whisper-1", "gpt-4o")))
                .thenReturn(List.of("gpt-4o"));

        List<String> missingModels = new MissingModelQueryService(abilityRepository, modelRepository).listMissingModels();

        assertThat(missingModels).containsExactly("whisper-1");
    }
}
