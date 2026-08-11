package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.model.ModelCommandService;
import com.tingyao.ai.newapi.domain.model.ModelQueryService;
import com.tingyao.ai.newapi.domain.model.MissingModelQueryService;
import com.tingyao.ai.newapi.domain.model.sync.ModelSyncPreviewResult;
import com.tingyao.ai.newapi.domain.model.sync.ModelSyncResult;
import com.tingyao.ai.newapi.domain.model.sync.ModelSyncService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.model.ModelUpsertRequest;
import com.tingyao.ai.newapi.web.dto.model.ModelView;
import com.tingyao.ai.newapi.web.dto.model.sync.ModelSyncRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@AdminAuth
@RequestMapping("/api/models")
public class ModelController {

    private final ModelQueryService modelQueryService;
    private final ModelCommandService modelCommandService;
    private final MissingModelQueryService missingModelQueryService;
    private final ModelSyncService modelSyncService;

    public ModelController(ModelQueryService modelQueryService,
                           ModelCommandService modelCommandService,
                           MissingModelQueryService missingModelQueryService,
                           ModelSyncService modelSyncService) {
        this.modelQueryService = modelQueryService;
        this.modelCommandService = modelCommandService;
        this.missingModelQueryService = missingModelQueryService;
        this.modelSyncService = modelSyncService;
    }

    @GetMapping("/")
    public ApiResponse<Map<String, Object>> listModels(@RequestParam(name = "vendor", required = false) String vendor,
                                                       @RequestParam(name = "status", required = false) Integer status,
                                                       @RequestParam(name = "sync_official", required = false) Integer syncOfficial,
                                                       @RequestParam(name = "p", defaultValue = "1") int page,
                                                       @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        MetadataPageResult<ModelView> pageResult = modelQueryService.listModels(vendor, status, syncOfficial, page, pageSize);
        Map<String, Object> data = toPageData(pageResult);
        data.put("vendor_counts", modelQueryService.getVendorCounts());
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    @GetMapping("/search")
    public ApiResponse<Map<String, Object>> searchModels(@RequestParam(name = "keyword", required = false) String keyword,
                                                         @RequestParam(name = "vendor", required = false) String vendor,
                                                         @RequestParam(name = "status", required = false) Integer status,
                                                         @RequestParam(name = "sync_official", required = false) Integer syncOfficial,
                                                         @RequestParam(name = "p", defaultValue = "1") int page,
                                                         @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        MetadataPageResult<ModelView> pageResult = modelQueryService.searchModels(
                keyword,
                vendor,
                status,
                syncOfficial,
                page,
                pageSize
        );
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @GetMapping("/missing")
    public ApiResponse<java.util.List<String>> listMissingModels() {
        return ApiResponse.success(missingModelQueryService.listMissingModels(), RequestContextHolder.getRequestId());
    }

    @GetMapping("/sync_upstream/preview")
    public ApiResponse<ModelSyncPreviewResult> previewUpstreamSync(
            @RequestParam(name = "locale", required = false) String locale,
            @RequestParam(name = "source", required = false) String source) {
        return ApiResponse.success(modelSyncService.preview(locale, source), RequestContextHolder.getRequestId());
    }

    @PostMapping("/sync_upstream")
    public ApiResponse<ModelSyncResult> syncUpstreamModels(@RequestBody(required = false) ModelSyncRequest request) {
        return ApiResponse.success(modelSyncService.sync(request), RequestContextHolder.getRequestId());
    }

    @GetMapping("/{id}")
    public ApiResponse<ModelView> getModel(@PathVariable Integer id) {
        return ApiResponse.success(modelQueryService.getModel(id), RequestContextHolder.getRequestId());
    }

    @PostMapping("/")
    public ApiResponse<ModelView> createModel(@Valid @RequestBody ModelUpsertRequest request) {
        return ApiResponse.success(modelCommandService.createModel(request), RequestContextHolder.getRequestId());
    }

    @PutMapping("/")
    public ApiResponse<ModelView> updateModel(@Valid @RequestBody ModelUpsertRequest request,
                                              @RequestParam(name = "status_only", defaultValue = "false") String statusOnly) {
        boolean updateStatusOnly = "true".equals(statusOnly);
        return ApiResponse.success(
                modelCommandService.updateModel(request, updateStatusOnly),
                RequestContextHolder.getRequestId()
        );
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteModel(@PathVariable Integer id) {
        modelCommandService.deleteModel(id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private Map<String, Object> toPageData(MetadataPageResult<ModelView> pageResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }
}
