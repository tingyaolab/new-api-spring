package com.tingyao.ai.newapi.web.controller.billing;

import com.tingyao.ai.newapi.domain.billing.sync.RatioSyncService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncRequest;
import com.tingyao.ai.newapi.web.dto.billing.RatioSyncResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 提供超级管理员使用的上游倍率同步预览。 */
@RestController
@RootAuth
@RequestMapping("/api/ratio_sync")
public class RatioSyncController {

    private final RatioSyncService ratioSyncService;
    private final I18nService i18nService;

    public RatioSyncController(RatioSyncService ratioSyncService, I18nService i18nService) {
        this.ratioSyncService = ratioSyncService;
        this.i18nService = i18nService;
    }

    @GetMapping("/channels")
    public Map<String, Object> listChannels() {
        return success(ratioSyncService.listSyncableChannels());
    }

    @PostMapping("/fetch")
    public ResponseEntity<Map<String, Object>> fetch(@RequestBody(required = false) RatioSyncRequest request) {
        if (request == null) {
            return ResponseEntity.badRequest().body(failure(i18nService.translate(I18nMessageKeys.COMMON_INVALID_PARAMS)));
        }
        RatioSyncResponse response = ratioSyncService.fetch(request);
        if (response == null) {
            return ResponseEntity.ok(failure(i18nService.translate(I18nMessageKeys.CHANNEL_NO_VALID_UPSTREAM)));
        }
        return ResponseEntity.ok(success(response));
    }

    private Map<String, Object> success(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    private Map<String, Object> failure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message);
        return body;
    }
}
