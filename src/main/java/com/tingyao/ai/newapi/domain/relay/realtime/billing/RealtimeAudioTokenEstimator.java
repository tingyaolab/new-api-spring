package com.tingyao.ai.newapi.domain.relay.realtime.billing;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import org.springframework.stereotype.Component;

/** 将 PCM 音频时长归一化为既有音频计费 token。 */
@Component
public class RealtimeAudioTokenEstimator {

    private static final int PCM16_BYTES_PER_SAMPLE = 2;
    private static final int TOKENS_PER_MINUTE = 1000;
    private static final int QWEN_TTS_TOKENS_PER_SECOND = 50;

    public int estimateInputAudioTokens(int audioBytes, int sampleRateHertz, int channelCount) {
        if (audioBytes <= 0 || sampleRateHertz <= 0 || channelCount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime audio segment is invalid");
        }
        long bytesPerSecond = (long) sampleRateHertz * PCM16_BYTES_PER_SAMPLE * channelCount;
        long durationSeconds = (audioBytes + bytesPerSecond - 1) / bytesPerSecond;
        long tokens = (durationSeconds * TOKENS_PER_MINUTE + 59) / 60;
        if (tokens > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime audio segment is too large");
        }
        return (int) tokens;
    }

    /** Qwen TTS 按官方规则：每秒输出音频为 50 token，不足一秒按一秒计。 */
    public int estimateQwenTtsOutputAudioTokens(int audioBytes, int sampleRateHertz, int channelCount) {
        if (audioBytes <= 0 || sampleRateHertz <= 0 || channelCount <= 0) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime audio segment is invalid");
        }
        long bytesPerSecond = (long) sampleRateHertz * PCM16_BYTES_PER_SAMPLE * channelCount;
        long durationSeconds = (audioBytes + bytesPerSecond - 1) / bytesPerSecond;
        long tokens = durationSeconds * QWEN_TTS_TOKENS_PER_SECOND;
        if (tokens > Integer.MAX_VALUE) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Realtime audio segment is too large");
        }
        return (int) tokens;
    }
}
