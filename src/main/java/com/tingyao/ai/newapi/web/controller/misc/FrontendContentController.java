package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.content.FrontendContentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 前端公开静态内容入口。 */
@RestController
public class FrontendContentController {

    private final FrontendContentService frontendContentService;

    public FrontendContentController(FrontendContentService frontendContentService) {
        this.frontendContentService = frontendContentService;
    }

    @GetMapping("/api/home_page_content")
    public ApiResponse<String> getHomePageContent() {
        return success(frontendContentService.getHomePageContent());
    }

    @GetMapping("/api/notice")
    public ApiResponse<String> getNotice() {
        return success(frontendContentService.getNotice());
    }

    @GetMapping("/api/about")
    public ApiResponse<String> getAbout() {
        return success(frontendContentService.getAbout());
    }

    @GetMapping("/api/user-agreement")
    public ApiResponse<String> getUserAgreement() {
        return success(frontendContentService.getUserAgreement());
    }

    @GetMapping("/api/privacy-policy")
    public ApiResponse<String> getPrivacyPolicy() {
        return success(frontendContentService.getPrivacyPolicy());
    }

    private ApiResponse<String> success(String content) {
        return ApiResponse.success(content, RequestContextHolder.getRequestId());
    }
}
