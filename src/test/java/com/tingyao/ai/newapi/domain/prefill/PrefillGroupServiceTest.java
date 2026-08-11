package com.tingyao.ai.newapi.domain.prefill;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.entity.PrefillGroupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.prefill.repository.PrefillGroupRepository;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupCreateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupUpdateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupView;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PrefillGroupServiceTest {

    @Test
    void shouldPersistFrontendArrayAsJsonAndReturnItAsArray() throws Exception {
        PrefillGroupRepository repository = mock(PrefillGroupRepository.class);
        when(repository.isPersistenceAvailable()).thenReturn(true);
        ObjectMapper objectMapper = new ObjectMapper();
        PrefillGroupService service = new PrefillGroupService(repository, objectMapper);
        PrefillGroupCreateRequest request = new PrefillGroupCreateRequest();
        request.setName("常用模型");
        request.setType("model");
        request.setItems(objectMapper.readTree("[\"gpt-4o\",\"claude-3-5-sonnet\"]"));

        PrefillGroupView view = service.create(request);

        ArgumentCaptor<PrefillGroupEntity> captor = ArgumentCaptor.forClass(PrefillGroupEntity.class);
        verify(repository).insert(captor.capture());
        assertThat(captor.getValue().getItems()).isEqualTo("[\"gpt-4o\",\"claude-3-5-sonnet\"]");
        assertThat(view.getItems().isArray()).isTrue();
    }

    @Test
    void shouldKeepGoFullUpdateZeroValueBehaviorForOmittedFields() {
        PrefillGroupRepository repository = mock(PrefillGroupRepository.class);
        when(repository.isPersistenceAvailable()).thenReturn(true);
        PrefillGroupService service = new PrefillGroupService(repository, new ObjectMapper());
        PrefillGroupUpdateRequest request = new PrefillGroupUpdateRequest();
        request.setId(3);

        service.update(request);

        ArgumentCaptor<PrefillGroupEntity> captor = ArgumentCaptor.forClass(PrefillGroupEntity.class);
        verify(repository).update(captor.capture());
        assertThat(captor.getValue().getName()).isEmpty();
        assertThat(captor.getValue().getType()).isEmpty();
        assertThat(captor.getValue().getCreatedTime()).isZero();
    }
}
