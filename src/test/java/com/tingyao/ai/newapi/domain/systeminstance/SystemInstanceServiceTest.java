package com.tingyao.ai.newapi.domain.systeminstance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.entity.SystemInstanceEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.systeminstance.repository.SystemInstanceRepository;
import com.tingyao.ai.newapi.web.dto.systeminfo.SystemInstanceView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SystemInstanceServiceTest {

    private static final long NOW_SECONDS = 1_000L;

    private SystemInstanceRepository repository;
    private NewApiProperties properties;
    private SystemInstanceService service;

    @BeforeEach
    void setUp() {
        repository = mock(SystemInstanceRepository.class);
        properties = new NewApiProperties();
        properties.getSystemTask().setNodeName("node-a");
        properties.getSystemTask().setMasterNode(true);
        properties.getApp().setVersion("test-version");
        service = new SystemInstanceService(
                repository,
                new ObjectMapper(),
                properties,
                Clock.fixed(Instant.ofEpochSecond(NOW_SECONDS), ZoneOffset.UTC));
    }

    @Test
    void listInstancesMarksOnlineBoundaryAndStale() {
        when(repository.listInstances()).thenReturn(List.of(
                instance("online-node", NOW_SECONDS - 90L),
                instance("stale-node", NOW_SECONDS - 91L)));

        // Go 端使用 >90 秒才标记 stale
        List<SystemInstanceView> result = service.listInstances();

        assertThat(result).extracting(SystemInstanceView::getStatus)
                .containsExactly("online", "stale");
        assertThat(result.get(0).getStaleAfterSeconds()).isEqualTo(90L);
        assertThat(result.get(0).getInfo()).isInstanceOf(Map.class);
    }

    @Test
    void deleteStaleInstanceRejectsBlankNodeName() {
        assertThatThrownBy(() -> service.deleteStaleInstance(" "))
                .isInstanceOf(BusinessException.class)
                .hasMessage("node name is required");
    }

    @Test
    void deleteStaleInstanceRejectsOnlineOrMissingInstance() {
        when(repository.deleteStaleInstance("node-a", NOW_SECONDS - 90L)).thenReturn(false);

        // 与 Go ApiErrorMsg 文案一致
        assertThatThrownBy(() -> service.deleteStaleInstance("node-a"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("instance is not stale or no longer exists");
    }

    @Test
    @SuppressWarnings("unchecked")
    void reportCurrentInstanceUpsertsGoCompatibleInfo() throws Exception {
        when(repository.isPersistenceAvailable()).thenReturn(true);

        service.reportCurrentInstance();

        // 心跳 payload 需要被前端实例面板直接消费
        ArgumentCaptor<SystemInstanceEntity> captor = ArgumentCaptor.forClass(SystemInstanceEntity.class);
        verify(repository).upsert(captor.capture());
        SystemInstanceEntity entity = captor.getValue();
        Map<String, Object> info = new ObjectMapper().readValue(entity.getInfo(), Map.class);

        assertThat(entity.getNodeName()).isEqualTo("node-a");
        assertThat(entity.getStartedAt()).isEqualTo(NOW_SECONDS);
        assertThat(entity.getLastSeenAt()).isEqualTo(NOW_SECONDS);
        // 前端展示依赖这些顶层块
        assertThat(info.get("schema_version")).isEqualTo(1);
        assertThat((Map<String, Object>) info.get("node")).containsEntry("name", "node-a");
        assertThat((Map<String, Object>) info.get("role")).containsEntry("is_master", true);
        assertThat((Map<String, Object>) info.get("runtime")).containsEntry("version", "test-version");
        assertThat(info).containsKeys("host", "resources");
    }

    private SystemInstanceEntity instance(String nodeName, long lastSeenAt) {
        SystemInstanceEntity entity = new SystemInstanceEntity();
        entity.setNodeName(nodeName);
        entity.setStartedAt(NOW_SECONDS - 200L);
        entity.setLastSeenAt(lastSeenAt);
        entity.setInfo("{\"node\":{\"name\":\"" + nodeName + "\"}}");
        return entity;
    }
}
