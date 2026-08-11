package com.tingyao.ai.newapi.domain.channel.test;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.channel.disable.ChannelEnableService;
import com.tingyao.ai.newapi.domain.channel.ChannelConstants;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.entity.ChannelEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.channel.repository.ChannelRepository;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 单通道手动测试主入口
 * 对齐 Go controller/channel-test.go 的 OpenAI、Anthropic、Gemini 与 Codex 测试链路。
 */
@Service
public class ChannelTestService {

    private static final Logger log = LoggerFactory.getLogger(ChannelTestService.class);

    /** 未指定 test model 时的兜底模型，与 Go 端 testChannel 一致 */
    private static final String DEFAULT_TEST_MODEL = "gpt-4o-mini";

    private final ChannelRepository channelRepository;
    private final ChannelTestClient channelTestClient;
    private final ChannelEnableService channelEnableService;
    private final ChannelTestLogRecordService channelTestLogRecordService;
    private final I18nService i18nService;

    public ChannelTestService(ChannelRepository channelRepository,
                              ChannelTestClient channelTestClient,
                              ChannelEnableService channelEnableService,
                              ChannelTestLogRecordService channelTestLogRecordService,
                              I18nService i18nService) {
        this.channelRepository = channelRepository;
        this.channelTestClient = channelTestClient;
        this.channelEnableService = channelEnableService;
        this.channelTestLogRecordService = channelTestLogRecordService;
        this.i18nService = i18nService;
    }

    /**
     * 执行单通道手动测试
     * @param channelId 通道 ID
     * @param requestedModel 请求参数中的 model，可为空
     * @return 测试结果视图
     */
    public ChannelTestOutcome testChannel(Integer channelId, String requestedModel) {
        return testChannel(channelId, requestedModel, false);
    }

    public ChannelTestOutcome testChannel(Integer channelId, String requestedModel, boolean stream) {
        return testChannel(channelId, requestedModel, null, stream);
    }

    public ChannelTestOutcome testChannel(Integer channelId,
                                          String requestedModel,
                                          String endpointType,
                                          boolean stream) {
        if (channelId == null || channelId <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Channel id is required");
        }
        ChannelEntity channel = channelRepository.findById(channelId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Channel not found"));

        if (!isSupportedChannelType(channel.getType())) {
            return ChannelTestOutcome.failure(
                    i18nService.translate(I18nMessageKeys.COMMON_INVALID_INPUT),
                    0L,
                    "channel_type_unsupported");
        }

        String testModel = resolveTestModel(channel, requestedModel);
        ChannelTestClientResult clientResult = channelTestClient.send(
                channel, testModel, endpointType, stream);

        if (clientResult.isLocalError()) {
            ChannelTestOutcome outcome = ChannelTestOutcome.localFailure(
                    clientResult.getLocalErrorMessage(),
                    clientResult.getElapsedMillis(),
                    clientResult.getUsingKey()
            );
            channelTestLogRecordService.record(channel, testModel, stream, clientResult, outcome);
            return outcome;
        }
        int statusCode = clientResult.getStatusCode();
        if (statusCode < 200 || statusCode >= 300) {
            ChannelTestOutcome outcome = ChannelTestOutcome.upstreamFailure(
                    "Upstream returned status code " + statusCode,
                    clientResult.getElapsedMillis(),
                    "upstream_status_" + statusCode,
                    statusCode,
                    clientResult.getBody(),
                    clientResult.getUsingKey()
            );
            channelTestLogRecordService.record(channel, testModel, stream, clientResult, outcome);
            return outcome;
        }
        String bodyError = channelTestClient.detectResponseError(clientResult.getBody(), stream);
        if (bodyError != null) {
            ChannelTestOutcome outcome = ChannelTestOutcome.upstreamFailure(
                    bodyError,
                    clientResult.getElapsedMillis(),
                    "upstream_error",
                    statusCode,
                    clientResult.getBody(),
                    clientResult.getUsingKey()
            );
            channelTestLogRecordService.record(channel, testModel, stream, clientResult, outcome);
            return outcome;
        }
        if (!channelTestClient.hasRequiredUsage(clientResult.getBody(), stream)) {
            ChannelTestOutcome outcome = ChannelTestOutcome.upstreamFailure(
                    i18nService.translate(I18nMessageKeys.CHANNEL_TEST_USAGE_MISSING),
                    clientResult.getElapsedMillis(),
                    "channel_test_usage_missing",
                    statusCode,
                    clientResult.getBody(),
                    clientResult.getUsingKey()
            );
            channelTestLogRecordService.record(channel, testModel, stream, clientResult, outcome);
            return outcome;
        }

        // 成功路径：触发自动恢复；enableIfEligible 内部会做 status 与开关校验，安全幂等
        try {
            if (clientResult.getUsingKey() == null) {
                channelEnableService.enableIfEligible(channel.getId(), true);
            } else {
                channelEnableService.enableIfEligible(channel.getId(), clientResult.getUsingKey(), true);
            }
        } catch (RuntimeException exception) {
            // 自动恢复失败不应影响测试结果返回，仅打日志
            log.warn("Auto enable after channel test failed, channelId={}, reason={}",
                    channel.getId(), exception.getMessage());
        }
        log.info("Channel test succeeded, channelId={}, channelName={}, model={}, elapsedMs={}",
                channel.getId(), channel.getName(), testModel, clientResult.getElapsedMillis());
        ChannelTestOutcome outcome = ChannelTestOutcome.success(clientResult.getElapsedMillis());
        channelTestLogRecordService.record(channel, testModel, stream, clientResult, outcome);
        return outcome;
    }

    private boolean isSupportedChannelType(Integer channelType) {
        return Integer.valueOf(ChannelConstants.TYPE_OPENAI).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_ANTHROPIC).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_GEMINI).equals(channelType)
                || Integer.valueOf(ChannelConstants.TYPE_CODEX).equals(channelType);
    }

    /**
     * 决定实际用于测试的模型
     * 顺序：请求参数 -> channel.testModel -> channel.models 第一个 -> 默认 gpt-4o-mini
     * 对齐 Go testChannel 中的解析顺序
     */
    private String resolveTestModel(ChannelEntity channel, String requestedModel) {
        String normalized = normalize(requestedModel);
        if (normalized != null) {
            return normalized;
        }
        String channelTestModel = normalize(channel.getTestModel());
        if (channelTestModel != null) {
            return channelTestModel;
        }
        String models = normalize(channel.getModels());
        if (models != null) {
            String firstModel = normalize(models.split(",")[0]);
            if (firstModel != null) {
                return firstModel;
            }
        }
        return DEFAULT_TEST_MODEL;
    }

    private String normalize(String text) {
        if (text == null) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
