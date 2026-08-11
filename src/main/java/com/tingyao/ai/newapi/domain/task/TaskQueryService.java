package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.infrastructure.persistence.task.entity.TaskEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.task.repository.TaskRepository;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class TaskQueryService {

    private static final int DEFAULT_PAGE = 1;
    private static final int DEFAULT_SIZE = 20;
    private static final int MAX_SIZE = 100;

    private final TaskRepository taskRepository;
    private final TaskResponseConverter taskResponseConverter;

    public TaskQueryService(TaskRepository taskRepository, TaskResponseConverter taskResponseConverter) {
        this.taskRepository = taskRepository;
        this.taskResponseConverter = taskResponseConverter;
    }

    public MetadataPageResult<TaskView> list(TaskQueryCriteria criteria) {
        ensurePersistenceAvailable();

        TaskQueryCriteria normalizedCriteria = normalizeCriteria(criteria);
        int offset = (normalizedCriteria.getPage() - 1) * normalizedCriteria.getPageSize();

        long total = taskRepository.count(normalizedCriteria);
        List<TaskEntity> tasks = taskRepository.search(normalizedCriteria, offset, normalizedCriteria.getPageSize());
        List<TaskView> items = convertTasks(tasks, normalizedCriteria.isAdminView());

        return new MetadataPageResult<>(
                items,
                total,
                normalizedCriteria.getPage(),
                normalizedCriteria.getPageSize());
    }

    private void ensurePersistenceAvailable() {
        if (!taskRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Task persistence is not available");
        }
    }

    private TaskQueryCriteria normalizeCriteria(TaskQueryCriteria criteria) {
        TaskQueryCriteria sourceCriteria = criteria == null ? new TaskQueryCriteria() : criteria;
        TaskQueryCriteria normalizedCriteria = new TaskQueryCriteria();
        normalizedCriteria.setOwnerId(sourceCriteria.getOwnerId());
        normalizedCriteria.setPage(normalizePage(sourceCriteria.getPage()));
        normalizedCriteria.setPageSize(normalizePageSize(sourceCriteria.getPageSize()));
        normalizedCriteria.setPlatform(text(sourceCriteria.getPlatform()));
        normalizedCriteria.setTaskId(text(sourceCriteria.getTaskId()));
        normalizedCriteria.setStatus(text(sourceCriteria.getStatus()));
        normalizedCriteria.setAction(text(sourceCriteria.getAction()));
        normalizedCriteria.setChannelId(sourceCriteria.getChannelId());
        normalizedCriteria.setStartTimestamp(positive(sourceCriteria.getStartTimestamp()));
        normalizedCriteria.setEndTimestamp(positive(sourceCriteria.getEndTimestamp()));
        normalizedCriteria.setAdminView(sourceCriteria.isAdminView());
        return normalizedCriteria;
    }

    private int normalizePage(Integer page) {
        int normalizedPage = page == null ? DEFAULT_PAGE : page;
        if (normalizedPage < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "page must be greater than zero");
        }
        return normalizedPage;
    }

    private int normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize <= 0) {
            return DEFAULT_SIZE;
        }
        return Math.min(pageSize, MAX_SIZE);
    }

    private List<TaskView> convertTasks(List<TaskEntity> tasks, boolean adminView) {
        List<TaskView> taskViews = new ArrayList<>(tasks.size());
        for (TaskEntity task : tasks) {
            taskViews.add(taskResponseConverter.toTaskView(task, adminView));
        }
        return taskViews;
    }

    private String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Long positive(Long value) {
        return value == null || value <= 0 ? null : value;
    }
}
