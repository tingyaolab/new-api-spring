package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.relay.audio.model.AudioRelayUsageSnapshot;
import com.tingyao.ai.newapi.domain.relay.audio.model.ValidatedAudioRelayRequest;
import com.tingyao.ai.newapi.domain.relay.helper.token.RelayOutputTokenEstimator;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/** 统一构造独立音频 Relay 的请求预估和成功结算 usage。 */
@Component
public class AudioRelayUsageCalculator {

    private static final int PCM_SAMPLE_RATE = 24_000;
    private static final int PCM_BYTES_PER_SAMPLE = 2;
    private static final int PCM_CHANNELS = 1;
    private static final int AUDIO_TOKENS_PER_MINUTE = 1_000;
    private static final int BYTES_PER_FALLBACK_TOKEN = 1_000;

    private final AudioDurationResolver audioDurationResolver;
    private final RelayOutputTokenEstimator relayOutputTokenEstimator;

    public AudioRelayUsageCalculator(AudioDurationResolver audioDurationResolver,
                                     RelayOutputTokenEstimator relayOutputTokenEstimator) {
        this.audioDurationResolver = audioDurationResolver;
        this.relayOutputTokenEstimator = relayOutputTokenEstimator;
    }

    public AudioRelayUsageSnapshot estimateSpeechRequest(ValidatedAudioRelayRequest request) {
        return snapshot(estimateSpeechInputTokens(request), 0, 0, 0);
    }

    public AudioRelayUsageSnapshot estimateMultipartRequest(MultipartHttpServletRequest request) {
        if (request == null) {
            throw invalidUploadedAudio();
        }
        List<MultipartFile> audioFiles = request.getFiles("file");
        int inputAudioTokens = 0;
        // Go 按每个 file 的时长分别舍入后累加，不能先合并秒数。
        for (MultipartFile audioFile : audioFiles) {
            inputAudioTokens = checkedAdd(inputAudioTokens,
                    toAudioTokens(audioDurationResolver.resolveUploadedAudioDuration(audioFile)));
        }
        return snapshot(0, 0, inputAudioTokens, 0);
    }

    public AudioRelayUsageSnapshot resolveSpeechUsage(ValidatedAudioRelayRequest request, byte[] responseBody) {
        int inputTextTokens = estimateSpeechInputTokens(request);
        int outputAudioTokens = estimateSpeechOutputAudioTokens(request, responseBody);
        return snapshot(inputTextTokens, 0, 0, outputAudioTokens);
    }

    /** STT/translation 成功响应优先使用上游 usage，缺失时保留请求阶段的时长预估。 */
    public AudioRelayUsageSnapshot resolveMultipartUsage(AudioRelayUsageSnapshot upstreamUsage,
                                                          AudioRelayUsageSnapshot requestEstimate) {
        if (upstreamUsage != null && upstreamUsage.hasBillableTokens()) {
            return upstreamUsage;
        }
        return requestEstimate == null ? snapshot(0, 0, 0, 0) : requestEstimate;
    }

    private int estimateSpeechInputTokens(ValidatedAudioRelayRequest request) {
        String input = request == null ? null : request.getInput();
        String model = request == null ? null : request.getModel();
        if (input == null || input.isEmpty()) {
            return 1;
        }
        if (model != null && model.toLowerCase(Locale.ROOT).contains("gpt")) {
            // GPT 模型沿用现有模型估算器，避免重新维护第二套文本规则。
            return Math.max(1, relayOutputTokenEstimator.estimateByModel(model, input));
        }
        return Math.max(1, input.codePointCount(0, input.length()));
    }

    private int estimateSpeechOutputAudioTokens(ValidatedAudioRelayRequest request, byte[] responseBody) {
        if (responseBody == null || responseBody.length == 0) {
            return 0;
        }
        String responseFormat = request == null ? null : request.getResponseFormat();
        if ("pcm".equalsIgnoreCase(responseFormat)) {
            // OpenAI TTS PCM 固定为 24kHz、16-bit、单声道。
            double durationSeconds = responseBody.length
                    / (double) (PCM_SAMPLE_RATE * PCM_BYTES_PER_SAMPLE * PCM_CHANNELS);
            return toAudioTokens(durationSeconds);
        }
        OptionalDouble durationSeconds = audioDurationResolver.resolveResponseAudioDuration(responseBody, responseFormat);
        if (durationSeconds.isPresent()) {
            return toAudioTokens(durationSeconds.getAsDouble());
        }
        // 只有元数据解析失败时按响应大小估算，避免把压缩格式恒定误计为字节数。
        return (responseBody.length + BYTES_PER_FALLBACK_TOKEN - 1) / BYTES_PER_FALLBACK_TOKEN;
    }

    private int toAudioTokens(double durationSeconds) {
        if (!Double.isFinite(durationSeconds) || durationSeconds < 0D) {
            throw invalidUploadedAudio();
        }
        // 与 Go QuotaRound(ceil(duration) / 60 * 1000) 使用相同的 HALF_UP 规则。
        BigDecimal roundedSeconds = BigDecimal.valueOf(Math.ceil(durationSeconds));
        BigDecimal tokens = roundedSeconds.multiply(BigDecimal.valueOf(AUDIO_TOKENS_PER_MINUTE))
                .divide(BigDecimal.valueOf(60), 0, RoundingMode.HALF_UP);
        if (tokens.compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0) {
            throw invalidUploadedAudio();
        }
        return tokens.intValueExact();
    }

    private AudioRelayUsageSnapshot snapshot(int inputTextTokens,
                                             int outputTextTokens,
                                             int inputAudioTokens,
                                             int outputAudioTokens) {
        return new AudioRelayUsageSnapshot(inputTextTokens, outputTextTokens, inputAudioTokens, outputAudioTokens,
                checkedAdd(checkedAdd(inputTextTokens, outputTextTokens), checkedAdd(inputAudioTokens, outputAudioTokens)));
    }

    private int checkedAdd(int left, int right) {
        long sum = (long) left + right;
        if (sum > Integer.MAX_VALUE) {
            throw invalidUploadedAudio();
        }
        return (int) sum;
    }

    private I18nBusinessException invalidUploadedAudio() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.AUDIO_FILE_INVALID);
    }
}
