package com.tingyao.ai.newapi.web.controller.misc;

import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.support.status.StatusTestService;
import com.tingyao.ai.newapi.support.status.model.StatusTestResult;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.dto.health.HttpStatsView;
import com.tingyao.ai.newapi.web.dto.health.StatusTestResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理员数据库与 HTTP 状态测试入口。 */
@AdminAuth
@RestController
public class StatusTestController {

    private final StatusTestService statusTestService;
    private final I18nService i18nService;

    public StatusTestController(StatusTestService statusTestService, I18nService i18nService) {
        this.statusTestService = statusTestService;
        this.i18nService = i18nService;
    }

    @GetMapping("/api/status/test")
    public ResponseEntity<StatusTestResponse> testStatus() {
        StatusTestResult result = statusTestService.testStatus();
        if (!result.isDatabaseAvailable()) {
            String message = i18nService.translate(I18nMessageKeys.STATUS_DATABASE_CONNECTION_FAILED);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new StatusTestResponse(false, message, null));
        }

        String message = i18nService.translate(I18nMessageKeys.STATUS_SERVER_RUNNING);
        HttpStatsView httpStats = new HttpStatsView(result.getActiveConnections());
        return ResponseEntity.ok(new StatusTestResponse(true, message, httpStats));
    }
}
