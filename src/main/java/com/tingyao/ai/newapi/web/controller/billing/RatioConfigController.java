package com.tingyao.ai.newapi.web.controller.billing;

import com.tingyao.ai.newapi.domain.billing.query.RatioExportService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.dto.billing.RatioConfigResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class RatioConfigController {

    private final RatioExportService ratioExportService;
    private final I18nService i18nService;

    public RatioConfigController(RatioExportService ratioExportService, I18nService i18nService) {
        this.ratioExportService = ratioExportService;
        this.i18nService = i18nService;
    }

    @GetMapping("/ratio_config")
    public ResponseEntity<RatioConfigResponse> getRatioConfig() {
        if (!ratioExportService.isExposeEnabled()) {
            String message = i18nService.translate(I18nMessageKeys.RATIO_CONFIG_NOT_ENABLED);
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(new RatioConfigResponse(false, message, null));
        }
        return ResponseEntity.ok(new RatioConfigResponse(true, "", ratioExportService.getExposedData()));
    }
}
