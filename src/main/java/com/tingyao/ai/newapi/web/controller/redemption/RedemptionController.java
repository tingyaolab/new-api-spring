package com.tingyao.ai.newapi.web.controller.redemption;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionManagementService;
import com.tingyao.ai.newapi.domain.payment.redemption.RedemptionQueryService;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionCreationResult;
import com.tingyao.ai.newapi.domain.payment.redemption.model.RedemptionSummary;
import com.tingyao.ai.newapi.infrastructure.persistence.redemption.entity.RedemptionEntity;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.redemption.RedemptionCreateRequest;
import com.tingyao.ai.newapi.web.dto.redemption.RedemptionUpdateRequest;
import com.tingyao.ai.newapi.web.dto.redemption.RedemptionView;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 管理员兑换码管理接口。 */
@RestController
@AdminAuth
@RequestMapping("/api/redemption")
public class RedemptionController {

    private final RedemptionQueryService redemptionQueryService;
    private final RedemptionManagementService redemptionManagementService;

    public RedemptionController(RedemptionQueryService redemptionQueryService,
                                RedemptionManagementService redemptionManagementService) {
        this.redemptionQueryService = redemptionQueryService;
        this.redemptionManagementService = redemptionManagementService;
    }

    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listAll(
            @RequestParam(name = "p", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "ps", required = false) Integer legacyPageSize,
            @RequestParam(name = "size", required = false) Integer tokenPageSize) {
        return pageResponse(redemptionQueryService.listAll(
                page, resolvePageSize(pageSize, legacyPageSize, tokenPageSize)));
    }

    @GetMapping("/search")
    public ApiResponse<Map<String, Object>> search(
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "p", required = false) Integer page,
            @RequestParam(name = "page_size", required = false) Integer pageSize,
            @RequestParam(name = "ps", required = false) Integer legacyPageSize,
            @RequestParam(name = "size", required = false) Integer tokenPageSize) {
        return pageResponse(redemptionQueryService.search(
                keyword, status, page, resolvePageSize(pageSize, legacyPageSize, tokenPageSize)));
    }

    @GetMapping("/{id}")
    public ApiResponse<RedemptionView> getById(@PathVariable Integer id) {
        return ApiResponse.success(toView(redemptionQueryService.getById(id)), RequestContextHolder.getRequestId());
    }

    @PostMapping({"", "/"})
    public ApiResponse<List<String>> create(@RequestBody RedemptionCreateRequest request) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body must not be null");
        }
        RedemptionCreationResult result = redemptionManagementService.create(
                requireAuthContext().getUserId(),
                request.getName(),
                request.getQuota(),
                request.getCount(),
                request.getExpiredTime()
        );
        if (!result.isSuccessful()) {
            return ApiResponse.failure("Failed to create redemption code, please try again later",
                    result.getKeys(), RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(result.getKeys(), RequestContextHolder.getRequestId());
    }

    @PutMapping({"", "/"})
    public ApiResponse<RedemptionView> update(@RequestBody RedemptionUpdateRequest request,
                                              @RequestParam(name = "status_only", required = false) String statusOnly) {
        if (request == null) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Request body must not be null");
        }
        // Go 仅判断参数是否为空，status_only=false 也会进入只更新状态的路径。
        boolean updateStatusOnly = statusOnly != null && !statusOnly.isEmpty();
        RedemptionEntity redemptionEntity = redemptionManagementService.update(
                request.getId(),
                request.getName(),
                request.getQuota(),
                request.getStatus(),
                request.getExpiredTime(),
                updateStatusOnly
        );
        return ApiResponse.success(toView(redemptionEntity), RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/invalid")
    public ApiResponse<Integer> deleteInvalid() {
        int count = redemptionManagementService.deleteInvalid();
        return ApiResponse.success(count, RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Integer id) {
        redemptionManagementService.delete(id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private ApiResponse<Map<String, Object>> pageResponse(MetadataPageResult<RedemptionSummary> result) {
        List<RedemptionView> items = new ArrayList<>(result.getItems().size());
        for (RedemptionSummary summary : result.getItems()) {
            items.add(toView(summary));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", items);
        data.put("total", result.getTotal());
        data.put("page", result.getPage());
        data.put("page_size", result.getPageSize());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    private RedemptionView toView(RedemptionSummary summary) {
        return new RedemptionView(
                summary.getId(), summary.getUserId(), summary.getKey(), summary.getStatus(),
                summary.getName(), summary.getQuota(), summary.getCreatedTime(), summary.getRedeemedTime(),
                summary.getUsedUserId(), summary.getExpiredTime());
    }

    private RedemptionView toView(RedemptionEntity entity) {
        return new RedemptionView(
                entity.getId(), entity.getUserId(), entity.getKey(), entity.getStatus(), entity.getName(),
                entity.getQuota(), entity.getCreatedTime(), entity.getRedeemedTime(), entity.getUsedUserId(),
                entity.getExpiredTime());
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null || authContext.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Administrator authentication required");
        }
        return authContext;
    }

    private Integer resolvePageSize(Integer pageSize, Integer legacyPageSize, Integer tokenPageSize) {
        if (pageSize != null && pageSize != 0) {
            return pageSize;
        }
        if (legacyPageSize != null && legacyPageSize != 0) {
            return legacyPageSize;
        }
        return tokenPageSize;
    }
}
