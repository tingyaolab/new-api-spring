package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.web.controller.task.TaskQueryRequest;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskQueryServiceTest {

    private TaskRepository taskRepository;
    private TaskQueryService taskQueryService;

    @BeforeEach
    void setUp() {
        taskRepository = mock(TaskRepository.class);
        taskQueryService = new TaskQueryService(taskRepository, new TaskResponseConverter());
        when(taskRepository.isPersistenceAvailable()).thenReturn(true);
    }

    @Test
    void listNormalizesQueryAndHidesSensitiveFieldsForUserView() {
        TaskEntity task = taskEntity();
        when(taskRepository.count(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        when(taskRepository.search(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(20),
                org.mockito.ArgumentMatchers.eq(20))).thenReturn(List.of(task));

        MetadataPageResult<TaskView> result = taskQueryService.list(userCriteria());

        ArgumentCaptor<TaskQueryCriteria> criteriaCaptor = ArgumentCaptor.forClass(TaskQueryCriteria.class);
        org.mockito.Mockito.verify(taskRepository).count(criteriaCaptor.capture());
        TaskQueryCriteria normalizedCriteria = criteriaCaptor.getValue();
        assertThat(normalizedCriteria.getOwnerId()).isEqualTo(7);
        assertThat(normalizedCriteria.getPlatform()).isEqualTo("kling");
        assertThat(normalizedCriteria.getTaskId()).isEqualTo("task_abc");
        assertThat(normalizedCriteria.getStartTimestamp()).isNull();
        assertThat(normalizedCriteria.getPage()).isEqualTo(2);

        TaskView view = result.getItems().get(0);
        assertThat(view.getTaskId()).isEqualTo("task_abc");
        assertThat(view.getChannelId()).isNull();
        assertThat(view.getQuota()).isNull();
    }

    @Test
    void listKeepsAdminOnlyFieldsForAdminView() {
        when(taskRepository.count(org.mockito.ArgumentMatchers.any())).thenReturn(1L);
        when(taskRepository.search(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq(0),
                org.mockito.ArgumentMatchers.eq(20))).thenReturn(List.of(taskEntity()));

        TaskQueryCriteria criteria = new TaskQueryCriteria();
        criteria.setAdminView(true);
        MetadataPageResult<TaskView> result = taskQueryService.list(criteria);

        TaskView view = result.getItems().get(0);
        assertThat(view.getChannelId()).isEqualTo(88);
        assertThat(view.getQuota()).isEqualTo(100);
    }

    @Test
    void listRejectsInvalidPage() {
        TaskQueryCriteria criteria = new TaskQueryCriteria();
        criteria.setPage(0);

        assertThatThrownBy(() -> taskQueryService.list(criteria))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void taskStatusMapsNotStartToUnknown() {
        assertThat(TaskStatus.NOT_START.toOpenAiVideoStatus()).isEqualTo("unknown");
    }

    @Test
    void taskIdGeneratorCreatesPublicTaskId() {
        String taskId = TaskIdGenerator.generate();

        assertThat(taskId).startsWith("task_");
        assertThat(taskId).hasSize(37);
    }

    @Test
    void taskQueryRequestAcceptsUnderscoreQueryAliases() {
        TaskQueryRequest request = new TaskQueryRequest();
        request.setPage_size(30);
        request.setTask_id("task_alias");
        request.setChannel_id(9);
        request.setStart_timestamp(100L);
        request.setEnd_timestamp(200L);

        TaskQueryCriteria criteria = request.toCriteria();

        assertThat(criteria.getPageSize()).isEqualTo(30);
        assertThat(criteria.getTaskId()).isEqualTo("task_alias");
        assertThat(criteria.getChannelId()).isEqualTo(9);
        assertThat(criteria.getStartTimestamp()).isEqualTo(100L);
        assertThat(criteria.getEndTimestamp()).isEqualTo(200L);
    }

    private TaskQueryCriteria userCriteria() {
        TaskQueryCriteria criteria = new TaskQueryCriteria();
        criteria.setOwnerId(7);
        criteria.setPage(2);
        criteria.setPageSize(20);
        criteria.setPlatform(" kling ");
        criteria.setTaskId(" task_abc ");
        criteria.setStartTimestamp(0L);
        return criteria;
    }

    private TaskEntity taskEntity() {
        TaskEntity task = new TaskEntity();
        task.setId(1L);
        task.setTaskId("task_abc");
        task.setPlatform("kling");
        task.setUserId(7);
        task.setGroup("default");
        task.setChannelId(88);
        task.setQuota(100);
        task.setAction("generate");
        task.setStatus(TaskStatus.SUBMITTED.name());
        task.setFailReason("");
        task.setSubmitTime(1000L);
        task.setStartTime(0L);
        task.setFinishTime(0L);
        task.setProgress("0%");
        task.setProperties("{}");
        task.setData("{}");
        return task;
    }
}
