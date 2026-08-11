package com.tingyao.ai.newapi.web.controller.model;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.model.MetadataPageResult;
import com.tingyao.ai.newapi.domain.model.VendorService;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.model.VendorUpsertRequest;
import com.tingyao.ai.newapi.web.dto.model.VendorView;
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
@RequestMapping("/api/vendors")
public class VendorController {

    private final VendorService vendorService;

    public VendorController(VendorService vendorService) {
        this.vendorService = vendorService;
    }

    @GetMapping("/")
    public ApiResponse<Map<String, Object>> listVendors(@RequestParam(name = "p", defaultValue = "1") int page,
                                                        @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        return ApiResponse.success(toPageData(vendorService.listVendors(page, pageSize)), RequestContextHolder.getRequestId());
    }

    @GetMapping("/search")
    public ApiResponse<Map<String, Object>> searchVendors(@RequestParam(name = "keyword", required = false) String keyword,
                                                          @RequestParam(name = "p", defaultValue = "1") int page,
                                                          @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        return ApiResponse.success(toPageData(vendorService.searchVendors(keyword, page, pageSize)), RequestContextHolder.getRequestId());
    }

    @GetMapping("/{id}")
    public ApiResponse<VendorView> getVendor(@PathVariable Integer id) {
        return ApiResponse.success(vendorService.getVendor(id), RequestContextHolder.getRequestId());
    }

    @PostMapping("/")
    public ApiResponse<VendorView> createVendor(@Valid @RequestBody VendorUpsertRequest request) {
        return ApiResponse.success(vendorService.createVendor(request), RequestContextHolder.getRequestId());
    }

    @PutMapping("/")
    public ApiResponse<VendorView> updateVendor(@Valid @RequestBody VendorUpsertRequest request) {
        return ApiResponse.success(vendorService.updateVendor(request), RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteVendor(@PathVariable Integer id) {
        vendorService.deleteVendor(id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private Map<String, Object> toPageData(MetadataPageResult<VendorView> pageResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }
}
