package com.tingyao.ai.newapi.web.controller.token;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.token.management.TokenCommandService;
import com.tingyao.ai.newapi.domain.token.management.TokenPageResult;
import com.tingyao.ai.newapi.domain.token.management.TokenQueryService;
import com.tingyao.ai.newapi.web.annotation.UserAuth;
import com.tingyao.ai.newapi.web.dto.token.TokenBatchDeleteRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenBatchKeyRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenCreateRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenKeyView;
import com.tingyao.ai.newapi.web.dto.token.TokenUpdateRequest;
import com.tingyao.ai.newapi.web.dto.token.TokenView;
import jakarta.validation.Valid;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
@RestController
@UserAuth
@RequestMapping("/api/token")
public class TokenController {

    private final TokenQueryService tokenQueryService;
    private final TokenCommandService tokenCommandService;

    public TokenController(TokenQueryService tokenQueryService, TokenCommandService tokenCommandService) {
        this.tokenQueryService = tokenQueryService;
        this.tokenCommandService = tokenCommandService;
    }

    @GetMapping({"", "/"})
    public ApiResponse<Map<String, Object>> listTokens(@RequestParam(name = "p", defaultValue = "1") int page,
                                                       @RequestParam(name = "size", defaultValue = "10") int size) {
        TokenPageResult<TokenView> pageResult = tokenQueryService.listTokens(requireAuthContext().getUserId(), page, size);
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @GetMapping("/search")
    public ApiResponse<Map<String, Object>> searchTokens(@RequestParam(name = "keyword", required = false) String keyword,
                                                         @RequestParam(name = "token", required = false) String token,
                                                         @RequestParam(name = "p", defaultValue = "1") int page,
                                                         @RequestParam(name = "size", defaultValue = "10") int size) {
        TokenPageResult<TokenView> pageResult = tokenQueryService.searchTokens(
                requireAuthContext().getUserId(),
                keyword,
                token,
                page,
                size
        );
        return ApiResponse.success(toPageData(pageResult), RequestContextHolder.getRequestId());
    }

    @GetMapping("/{id}")
    public ApiResponse<TokenView> getToken(@PathVariable Integer id) {
        TokenView tokenView = tokenQueryService.getToken(requireAuthContext().getUserId(), id);
        return ApiResponse.success(tokenView, RequestContextHolder.getRequestId());
    }

    @PostMapping("/{id}/key")
    public ApiResponse<TokenKeyView> getTokenKey(@PathVariable Integer id) {
        String rawKey = tokenQueryService.getRawKey(requireAuthContext().getUserId(), id);
        return ApiResponse.success(new TokenKeyView(rawKey), RequestContextHolder.getRequestId());
    }

    @PostMapping({"", "/"})
    public ApiResponse<Void> createToken(@Valid @RequestBody TokenCreateRequest request) {
        tokenCommandService.createToken(requireAuthContext().getUserId(), request);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PutMapping({"", "/"})
    public ApiResponse<TokenView> updateToken(@Valid @RequestBody TokenUpdateRequest request,
                                              @RequestParam(name = "status_only", required = false) String statusOnly) {
        Integer userId = requireAuthContext().getUserId();
        tokenCommandService.updateToken(userId, request, statusOnly != null && !statusOnly.isBlank());
        TokenView tokenView = tokenQueryService.getToken(userId, request.getId());
        return ApiResponse.success(tokenView, RequestContextHolder.getRequestId());
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteToken(@PathVariable Integer id) {
        tokenCommandService.deleteToken(requireAuthContext().getUserId(), id);
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @PostMapping("/batch")
    public ApiResponse<Integer> batchDeleteTokens(@Valid @RequestBody TokenBatchDeleteRequest request) {
        int deletedCount = tokenCommandService.batchDeleteTokens(requireAuthContext().getUserId(), request.getIds());
        return ApiResponse.success(deletedCount, RequestContextHolder.getRequestId());
    }

    @PostMapping("/batch/keys")
    public ApiResponse<Map<String, Map<Integer, String>>> getTokenKeys(@Valid @RequestBody TokenBatchKeyRequest request) {
        Map<String, Map<Integer, String>> data = new LinkedHashMap<>();
        data.put("keys", tokenQueryService.getRawKeys(requireAuthContext().getUserId(), request.getIds()));
        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    private Map<String, Object> toPageData(TokenPageResult<TokenView> pageResult) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("items", pageResult.getItems());
        data.put("total", pageResult.getTotal());
        data.put("page", pageResult.getPage());
        data.put("page_size", pageResult.getPageSize());
        return data;
    }

    private AuthContext requireAuthContext() {
        AuthContext authContext = AuthContextHolder.get();
        if (authContext == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        return authContext;
    }
}
