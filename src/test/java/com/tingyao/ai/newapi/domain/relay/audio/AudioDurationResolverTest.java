package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AudioDurationResolverTest {

    @TempDir
    Path temporaryDirectory;

    @Test
    void resolveUploadedAudioDurationReadsWavAndCleansTemporaryFile() throws Exception {
        AudioDurationResolver resolver = new AudioDurationResolver(temporaryDirectory);
        MockMultipartFile audioFile = new MockMultipartFile(
                "file", "sample.wav", "audio/wav", wavBytes(1.25D));

        double durationSeconds = resolver.resolveUploadedAudioDuration(audioFile);

        assertThat(durationSeconds).isCloseTo(1.25D, org.assertj.core.data.Offset.offset(0.01D));
        try (var files = Files.list(temporaryDirectory)) {
            assertThat(files).isEmpty();
        }
    }

    @Test
    void resolveUploadedAudioDurationRejectsUnreadableFileAndCleansTemporaryFile() throws Exception {
        AudioDurationResolver resolver = new AudioDurationResolver(temporaryDirectory);
        MockMultipartFile audioFile = new MockMultipartFile("file", "sample.wav", "audio/wav", new byte[] {1, 2, 3});

        assertThatThrownBy(() -> resolver.resolveUploadedAudioDuration(audioFile))
                .isInstanceOf(I18nBusinessException.class)
                .extracting(exception -> ((I18nBusinessException) exception).getMessageKey())
                .isEqualTo(I18nMessageKeys.AUDIO_FILE_INVALID);
        try (var files = Files.list(temporaryDirectory)) {
            assertThat(files).isEmpty();
        }
    }

    private byte[] wavBytes(double durationSeconds) {
        int sampleRate = 8_000;
        int bytesPerSample = 2;
        int dataLength = (int) (sampleRate * bytesPerSample * durationSeconds);
        ByteBuffer buffer = ByteBuffer.allocate(44 + dataLength).order(ByteOrder.LITTLE_ENDIAN);
        buffer.put("RIFF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(36 + dataLength);
        buffer.put("WAVEfmt ".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(16);
        buffer.putShort((short) 1);
        buffer.putShort((short) 1);
        buffer.putInt(sampleRate);
        buffer.putInt(sampleRate * bytesPerSample);
        buffer.putShort((short) bytesPerSample);
        buffer.putShort((short) 16);
        buffer.put("data".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        buffer.putInt(dataLength);
        return buffer.array();
    }
}
