package com.tingyao.ai.newapi.web.controller.channel;

import com.tingyao.ai.newapi.domain.channel.balance.ChannelBalanceResult;
import com.tingyao.ai.newapi.domain.channel.balance.ChannelBalanceService;
import com.tingyao.ai.newapi.domain.channel.codex.CodexChannelService;
import com.tingyao.ai.newapi.domain.channel.codex.enums.CodexWhamOperation;
import com.tingyao.ai.newapi.domain.channel.codex.model.CodexChannelResult;
import com.tingyao.ai.newapi.domain.channel.ollama.OllamaChannelService;
import com.tingyao.ai.newapi.domain.channel.ollama.model.OllamaChannelResult;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.AdminAuth;
import com.tingyao.ai.newapi.web.annotation.RequirePermission;
import com.tingyao.ai.newapi.web.dto.channel.OllamaModelOperationRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** 承载渠道余额、Codex 与 Ollama 外部运维接口。 */
@RestController
@AdminAuth
@RequestMapping("/api/channel")
public class ChannelExternalOperationsController {

    private final ChannelBalanceService channelBalanceService;
    private final CodexChannelService codexChannelService;
    private final OllamaChannelService ollamaChannelService;
    private final I18nService i18nService;

    public ChannelExternalOperationsController(ChannelBalanceService channelBalanceService,
                                               CodexChannelService codexChannelService,
                                               OllamaChannelService ollamaChannelService,
                                               I18nService i18nService) {
        this.channelBalanceService = channelBalanceService;
        this.codexChannelService = codexChannelService;
        this.ollamaChannelService = ollamaChannelService;
        this.i18nService = i18nService;
    }

    /** 刷新 Codex OAuth 凭证，返回 Go 风格裸响应。 */
    @PostMapping("/{id}/codex/refresh")
    @RequirePermission("channel.sensitive_write")
    public Map<String, Object> refreshCodexCredential(@PathVariable Integer id) {
        CodexChannelResult result = codexChannelService.refreshCredential(id);
        if (!result.isSuccess()) {
            return rawFailure(i18nService.translate(result.getMessageKey()));
        }
        Map<String, Object> body = rawSuccess(result.getData());
        body.put("message", i18nService.translate(I18nMessageKeys.CHANNEL_CODEX_CREDENTIAL_REFRESHED));
        return body;
    }

    /** 非流式拉取会等待 Ollama 上游完成。 */
    @PostMapping("/ollama/pull")
    @RequirePermission("channel.sensitive_write")
    public ResponseEntity<Map<String, Object>> pullOllamaModel(
            @RequestBody(required = false) OllamaModelOperationRequest request) {
        return toOllamaRawResult(ollamaChannelService.pullModel(request));
    }

    /** 流式拉取按 Go 的 SSE 帧协议返回进度。 */
    @PostMapping("/ollama/pull/stream")
    @RequirePermission("channel.sensitive_write")
    public ResponseEntity<StreamingResponseBody> pullOllamaModelStream(
            @RequestBody(required = false) OllamaModelOperationRequest request) {
        OllamaChannelResult validationResult = ollamaChannelService.validateModelOperation(request);
        if (!validationResult.isSuccess()) {
            HttpStatus status = validationResult.getErrorCode() == null
                    ? HttpStatus.INTERNAL_SERVER_ERROR : validationResult.getErrorCode().getHttpStatus();
            return ResponseEntity.status(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(outputStream -> writeOllamaRawError(outputStream, validationResult));
        }
        StreamingResponseBody responseBody = outputStream -> writeOllamaPullStream(outputStream, request);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                .header(HttpHeaders.CONNECTION, "keep-alive")
                .header("Access-Control-Allow-Origin", "*")
                .contentType(MediaType.TEXT_EVENT_STREAM)
                .body(responseBody);
    }

    /** 删除模型仍由 Ollama 服务校验渠道类型。 */
    @DeleteMapping("/ollama/delete")
    @RequirePermission("channel.sensitive_write")
    public ResponseEntity<Map<String, Object>> deleteOllamaModel(
            @RequestBody(required = false) OllamaModelOperationRequest request) {
        return toOllamaRawResult(ollamaChannelService.deleteModel(request));
    }

    @GetMapping("/ollama/version/{id}")
    @RequirePermission("channel.sensitive_write")
    public ResponseEntity<Map<String, Object>> getOllamaVersion(@PathVariable Integer id) {
        return toOllamaRawResult(ollamaChannelService.fetchVersion(id));
    }

    /** 用量读取只要求渠道读取权限。 */
    @GetMapping("/{id}/codex/usage")
    @RequirePermission("channel.read")
    public Map<String, Object> getCodexUsage(@PathVariable Integer id) {
        return toCodexRawResult(codexChannelService.manageUsage(id, CodexWhamOperation.USAGE));
    }

    @GetMapping("/{id}/codex/usage/reset-credits")
    @RequirePermission("channel.read")
    public Map<String, Object> getCodexResetCredits(@PathVariable Integer id) {
        return toCodexRawResult(codexChannelService.manageUsage(id, CodexWhamOperation.RESET_CREDITS));
    }

    @PostMapping("/{id}/codex/usage/reset")
    @RequirePermission("channel.operate")
    public Map<String, Object> resetCodexUsage(@PathVariable Integer id) {
        return toCodexRawResult(codexChannelService.manageUsage(id, CodexWhamOperation.RESET_USAGE));
    }

    /** 单渠道余额响应保持顶层 balance。 */
    @GetMapping("/update_balance/{id}")
    @RequirePermission("channel.operate")
    public Map<String, Object> refreshChannelBalance(@PathVariable Integer id) {
        ChannelBalanceResult result = channelBalanceService.refreshChannel(id);
        if (!result.isSuccess()) {
            return rawFailure(i18nService.translate(result.getMessageKey()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("balance", result.getBalance());
        return body;
    }

    @GetMapping("/update_balance")
    @RequirePermission("channel.operate")
    public Map<String, Object> refreshAllChannelBalances() {
        channelBalanceService.refreshAllChannels();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        return body;
    }

    /** Codex 上游状态需要保留在裸响应中。 */
    private Map<String, Object> toCodexRawResult(CodexChannelResult result) {
        if (result.getUpstreamStatus() == null) {
            return rawFailure(i18nService.translate(result.getMessageKey()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", result.isSuccess());
        body.put("message", result.isSuccess()
                ? ""
                : i18nService.translate(I18nMessageKeys.CHANNEL_CODEX_UPSTREAM_STATUS,
                Map.of("Status", result.getUpstreamStatus())));
        body.put("upstream_status", result.getUpstreamStatus());
        body.put("data", result.getData());
        return body;
    }

    /** Ollama 同步操作按业务错误选择 HTTP 状态。 */
    private ResponseEntity<Map<String, Object>> toOllamaRawResult(OllamaChannelResult result) {
        if (!result.isSuccess()) {
            HttpStatus status = result.getErrorCode() == null
                    ? HttpStatus.INTERNAL_SERVER_ERROR : result.getErrorCode().getHttpStatus();
            return ResponseEntity.status(status).body(rawFailure(i18nService.translate(result.getMessageKey())));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        if (result.getVersion() != null) {
            body.put("data", Map.of("version", result.getVersion()));
        } else {
            body.put("message", i18nService.translate(result.getMessageKey(), result.getTemplateData()));
        }
        return ResponseEntity.ok(body);
    }

    /** 上游流异常转成最终 SSE 错误帧。 */
    private void writeOllamaPullStream(OutputStream outputStream,
                                       OllamaModelOperationRequest request) throws IOException {
        OllamaChannelResult result = ollamaChannelService.pullModelStream(request, progress -> {
            try {
                writeSseEvent(outputStream, progress);
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        });
        if (result.isSuccess()) {
            writeSseEvent(outputStream, toOllamaStreamMessage(result));
        } else {
            writeSseEvent(outputStream, toOllamaStreamError(result));
        }
        writeSseEvent(outputStream, "[DONE]");
    }

    private String toOllamaStreamMessage(OllamaChannelResult result) {
        String message = i18nService.translate(result.getMessageKey(), result.getTemplateData());
        return "{\"message\":\"" + escapeJson(message) + "\"}";
    }

    private String toOllamaStreamError(OllamaChannelResult result) {
        return "{\"error\":\"" + escapeJson(i18nService.translate(result.getMessageKey())) + "\"}";
    }

    /** 每个 SSE 帧写入后立即刷新。 */
    private void writeSseEvent(OutputStream outputStream, String data) throws IOException {
        outputStream.write(("data: " + data + "\n\n").getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    private void writeOllamaRawError(OutputStream outputStream, OllamaChannelResult result) throws IOException {
        String message = escapeJson(i18nService.translate(result.getMessageKey()));
        outputStream.write(("{\"success\":false,\"message\":\"" + message + "\"}")
                .getBytes(StandardCharsets.UTF_8));
        outputStream.flush();
    }

    /** SSE JSON 字符串只转义协议必要字符。 */
    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }

    private Map<String, Object> rawSuccess(Object data) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", true);
        body.put("message", "");
        body.put("data", data);
        return body;
    }

    /** 缺少具体文案时使用通用 i18n 失败提示。 */
    private Map<String, Object> rawFailure(String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("success", false);
        body.put("message", message == null || message.isBlank()
                ? i18nService.translate(I18nMessageKeys.COMMON_OPERATION_FAILED) : message);
        return body;
    }
}
