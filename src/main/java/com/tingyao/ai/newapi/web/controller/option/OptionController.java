package com.tingyao.ai.newapi.web.controller.option;

import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.common.context.RequestContextHolder;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.web.ApiResponse;
import com.tingyao.ai.newapi.domain.channel.affinity.observation.ChannelAffinityObservationService;
import com.tingyao.ai.newapi.domain.option.OptionEntry;
import com.tingyao.ai.newapi.domain.systemsetting.SystemSettingCommandService;
import com.tingyao.ai.newapi.domain.systemsetting.OptionUpdateResult;
import com.tingyao.ai.newapi.domain.systemsetting.SystemSettingQueryService;
import com.tingyao.ai.newapi.domain.systemsetting.SystemSettingSensitivityPolicy;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.web.ClientIpResolver;
import com.tingyao.ai.newapi.web.dto.PaymentComplianceConfirmRequest;
import com.tingyao.ai.newapi.web.dto.PaymentComplianceView;
import com.tingyao.ai.newapi.web.annotation.RootAuth;
import com.tingyao.ai.newapi.web.dto.OptionUpdateRequest;
import com.tingyao.ai.newapi.web.dto.OptionView;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import java.util.List;
import java.util.Map;

@RestController
@RootAuth
@RequestMapping({"/api/option", "/api/options"})
public class OptionController {

    private static final String SENSITIVE_MASK = "******";

    private final SystemSettingQueryService systemSettingQueryService;
    private final SystemSettingCommandService systemSettingCommandService;
    private final ChannelAffinityObservationService channelAffinityObservationService;
    private final I18nService i18nService;
    private final ClientIpResolver clientIpResolver;

    public OptionController(SystemSettingQueryService systemSettingQueryService,
                            SystemSettingCommandService systemSettingCommandService,
                            ChannelAffinityObservationService channelAffinityObservationService,
                            I18nService i18nService,
                            ClientIpResolver clientIpResolver) {
        this.systemSettingQueryService = systemSettingQueryService;
        this.systemSettingCommandService = systemSettingCommandService;
        this.channelAffinityObservationService = channelAffinityObservationService;
        this.i18nService = i18nService;
        this.clientIpResolver = clientIpResolver;
    }

    @GetMapping({"", "/"})
    public ApiResponse<List<OptionView>> listOptions() {
        List<OptionView> items = systemSettingQueryService.listOptions().stream()
                .map(this::toView)
                .toList();
        return ApiResponse.success(items, RequestContextHolder.getRequestId());
    }

    @GetMapping("/{key}")
    public ApiResponse<OptionView> getOption(@PathVariable String key) {
        OptionEntry optionEntry = systemSettingQueryService.getOption(key);
        return ApiResponse.success(toView(optionEntry), RequestContextHolder.getRequestId());
    }

    @PutMapping({"", "/"})
    public ApiResponse<Void> updateOption(@Valid @RequestBody OptionUpdateRequest request) {
        OptionUpdateResult result = systemSettingCommandService.updateOption(request.getKey(), request.getValue());
        if (!result.isAccepted()) {
            String message = result.getMessageKey() == null
                    ? result.getMessage()
                    : i18nService.translate(result.getMessageKey(), result.getParameters());
            return ApiResponse.failure(message, RequestContextHolder.getRequestId());
        }
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    @GetMapping("/channel_affinity_cache")
    public Map<String, Object> getChannelAffinityCacheStats() {
        // 该前端弹窗消费 Go 原始响应壳
        return rawSuccess(channelAffinityObservationService.getCacheStats());
    }

    @DeleteMapping("/channel_affinity_cache")
    public ResponseEntity<Map<String, Object>> clearChannelAffinityCache(
            @RequestParam(name = "all", required = false) String all,
            @RequestParam(name = "rule_name", required = false) String ruleName) {
        if ("true".equals(all == null ? "" : all.trim())) {
            return ResponseEntity.ok(rawSuccess(Map.of("deleted", channelAffinityObservationService.clearAllCache())));
        }
        if (ruleName == null || ruleName.isBlank()) {
            // Go 缺参返回 400
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(rawFailure("缺少参数：rule_name，或使用 all=true 清空全部"));
        }
        try {
            return ResponseEntity.ok(rawSuccess(Map.of("deleted",
                    channelAffinityObservationService.clearCacheByRuleName(ruleName))));
        } catch (BusinessException exception) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(rawFailure(exception.getMessage()));
        }
    }

    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refreshOptions() {
        systemSettingCommandService.refreshOptions();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("definitionCount", systemSettingQueryService.getDefinitionCount());
        data.put("snapshotSize", systemSettingQueryService.getSnapshotSize());

        return ApiResponse.success(data, RequestContextHolder.getRequestId());
    }

    @PostMapping("/payment_compliance")
    public ApiResponse<PaymentComplianceView> confirmPaymentCompliance(@Valid @RequestBody PaymentComplianceConfirmRequest request,
                                                                      HttpServletRequest httpServletRequest) {
        PaymentComplianceView result = systemSettingCommandService.confirmPaymentCompliance(
                requireAuthContext(),
                Boolean.TRUE.equals(request.getConfirmed()),
                clientIpResolver.resolve(httpServletRequest)
        );
        return ApiResponse.success(result, RequestContextHolder.getRequestId());
    }

    @PostMapping("/rest_model_ratio")
    public ApiResponse<Void> resetModelRatio() {
        systemSettingCommandService.resetModelRatio();
        return ApiResponse.success(RequestContextHolder.getRequestId());
    }

    private OptionView toView(OptionEntry optionEntry) {
        boolean sensitive = isSensitive(optionEntry);
        return new OptionView(
                optionEntry.getKey(),
                maskValue(optionEntry, sensitive),
                optionEntry.isDefined(),
                optionEntry.isRequired(),
                sensitive,
                optionEntry.isHasDefaultValue(),
                optionEntry.getDescription()
        );
    }

    private String maskValue(OptionEntry optionEntry, boolean sensitive) {
        if (sensitive && optionEntry.getValue() != null) {
            return SENSITIVE_MASK;
        }
        return optionEntry.getValue();
    }

    private boolean isSensitive(OptionEntry optionEntry) {
        return optionEntry.isSensitive() || SystemSettingSensitivityPolicy.isSensitiveKey(optionEntry.getKey());
    }

    private Map<String, Object> rawSuccess(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    private Map<String, Object> rawFailure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank() ? "operation failed" : message);
        return body;
    }

    private AuthContext requireAuthContext() {
        return AuthContextHolder.get();
    }

}
