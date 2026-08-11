package com.tingyao.ai.newapi.web.controller.prefill;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.prefill.PrefillGroupService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupCreateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupUpdateRequest;
import com.tingyao.ai.newapi.web.dto.prefill.PrefillGroupView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@AdminAuth
@RequestMapping("/api/prefill_group")
public class PrefillGroupController {

    private final PrefillGroupService prefillGroupService;

    public PrefillGroupController(PrefillGroupService prefillGroupService) {
        this.prefillGroupService = prefillGroupService;
    }

    /** 支持无尾斜杠和带尾斜杠的前端请求。 */
    @GetMapping({"", "/"})
    public ApiResponse<List<PrefillGroupView>> list(@RequestParam(name = "type", required = false) String type) {
        return ApiResponse.success(prefillGroupService.list(type), RequestContextHolder.getRequestId());
    }

    /** 预填组写操作统一由管理员审计拦截器记录。 */
    @PostMapping({"", "/"})
    public ApiResponse<PrefillGroupView> create(@RequestBody PrefillGroupCreateRequest request) {
        return ApiResponse.success(prefillGroupService.create(request), RequestContextHolder.getRequestId());
    }

    @PutMapping({"", "/"})
    public ApiResponse<PrefillGroupView> update(@RequestBody PrefillGroupUpdateRequest request) {
        return ApiResponse.success(prefillGroupService.update(request), RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Integer id) {
        prefillGroupService.delete(id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }
}
