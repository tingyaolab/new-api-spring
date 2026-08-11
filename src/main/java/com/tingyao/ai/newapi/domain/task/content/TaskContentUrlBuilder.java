package com.tingyao.ai.newapi.domain.task.content;

import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Component;

/** 按 Go ServerAddress 规则构造公开视频内容代理地址。 */
@Component
public class TaskContentUrlBuilder {

    private static final String SERVER_ADDRESS_OPTION = "ServerAddress";

    private final OptionService optionService;

    public TaskContentUrlBuilder(OptionService optionService) {
        this.optionService = optionService;
    }

    public String buildVideoContentUrl(String taskId) {
        if (taskId == null || taskId.isBlank()) {
            throw new IllegalArgumentException("Task ID is required");
        }
        String path = "/v1/videos/" + taskId.trim() + "/content";
        String serverAddress = optionService.getValue(SERVER_ADDRESS_OPTION).orElse("").trim();
        // 未配置公开地址时保留相对路径，供当前请求域名访问。
        if (serverAddress.isBlank()) {
            return path;
        }
        return trimTrailingSlash(serverAddress) + path;
    }

    private String trimTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
