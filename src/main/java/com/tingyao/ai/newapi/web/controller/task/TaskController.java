package com.tingyao.ai.newapi.web.controller.task;

import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.task.TaskQueryCriteria;
import com.tingyao.ai.newapi.domain.task.TaskQueryService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.task.TaskView;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/task")
public class TaskController {

    private final TaskQueryService taskQueryService;

    public TaskController(TaskQueryService taskQueryService) {
        this.taskQueryService = taskQueryService;
    }

    @AdminAuth
    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listAll(@ModelAttribute TaskQueryRequest request) {
        TaskQueryCriteria criteria = request.toCriteria();
        criteria.setAdminView(true);
        return response(taskQueryService.list(criteria));
    }

    @UserAuth
    @GetMapping({"/self", "/self/"})
    public ApiResponse<Map<String, Object>> listSelf(@ModelAttribute TaskQueryRequest request) {
        if (AuthContextHolder.get() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        TaskQueryCriteria criteria = request.toCriteria();
        criteria.setOwnerId(AuthContextHolder.get().getUserId());
        criteria.setChannelId(null);
        criteria.setAdminView(false);
        return response(taskQueryService.list(criteria));
    }

    private ApiResponse<Map<String, Object>> response(MetadataPageResult<TaskView> result) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", result.getItems());
        data.put("total", result.getTotal());
        data.put("page", result.getPage());
        data.put("page_size", result.getPageSize());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }
}
