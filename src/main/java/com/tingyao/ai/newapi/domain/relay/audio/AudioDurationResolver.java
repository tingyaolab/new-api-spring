package com.tingyao.ai.newapi.domain.relay.audio;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.OptionalDouble;
import org.jaudiotagger.audio.AudioFile;
import org.jaudiotagger.audio.AudioFileIO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** 解析上传和上游音频响应的时长，临时文件在当前调用内清理。 */
@Component
public class AudioDurationResolver {

    private static final Logger log = LoggerFactory.getLogger(AudioDurationResolver.class);
    private static final String TEMP_FILE_PREFIX = "new-api-audio-";

    private final Path temporaryDirectory;

    public AudioDurationResolver() {
        this(Path.of(System.getProperty("java.io.tmpdir")));
    }

    AudioDurationResolver(Path temporaryDirectory) {
        this.temporaryDirectory = temporaryDirectory;
    }

    /** 上传音频无法解析时拒绝请求，避免使用无法计量的时长绕过预扣。 */
    public double resolveUploadedAudioDuration(MultipartFile audioFile) {
        if (audioFile == null || audioFile.isEmpty()) {
            throw invalidUploadedAudio();
        }
        // 后缀仅从白名单中选择，临时路径不使用客户端提供的文件名。
        String extension = resolveExtension(audioFile.getOriginalFilename(), audioFile.getContentType());
        if (extension == null) {
            throw invalidUploadedAudio();
        }
        Path temporaryFile = createTemporaryFile(extension);
        try {
            audioFile.transferTo(temporaryFile);
            return readDuration(temporaryFile);
        } catch (Exception exception) {
            throw invalidUploadedAudio();
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    /** 上游响应无法读取元数据时由调用方按响应大小兜底，不能影响已成功的转发。 */
    public OptionalDouble resolveResponseAudioDuration(byte[] responseBody, String responseFormat) {
        if (responseBody == null || responseBody.length == 0) {
            return OptionalDouble.empty();
        }
        String extension = resolveExtension(responseFormat, null);
        if (extension == null) {
            return OptionalDouble.empty();
        }
        Path temporaryFile;
        try {
            temporaryFile = createTemporaryFile(extension);
        } catch (I18nBusinessException exception) {
            return OptionalDouble.empty();
        }
        try {
            Files.write(temporaryFile, responseBody);
            return OptionalDouble.of(readDuration(temporaryFile));
        } catch (Exception exception) {
            // 上游二进制已经成功转发，日志不携带临时路径或音频内容。
            log.warn("Failed to parse upstream audio duration");
            return OptionalDouble.empty();
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private Path createTemporaryFile(String extension) {
        try {
            return Files.createTempFile(temporaryDirectory, TEMP_FILE_PREFIX, "." + extension);
        } catch (IOException exception) {
            log.warn("Failed to create temporary audio file");
            throw invalidUploadedAudio();
        }
    }

    private double readDuration(Path audioFilePath) throws Exception {
        AudioFile audioFile = AudioFileIO.read(audioFilePath.toFile());
        // 保留小数时长，之后按 Go 规则统一向上取整到秒。
        double durationSeconds = audioFile.getAudioHeader().getPreciseTrackLength();
        if (!Double.isFinite(durationSeconds) || durationSeconds < 0D) {
            throw new IOException("Invalid audio duration");
        }
        return durationSeconds;
    }

    private String resolveExtension(String filenameOrFormat, String contentType) {
        // 解析库通过文件后缀选择解码器，优先使用原文件后缀。
        String extension = extensionFromFilename(filenameOrFormat);
        if (extension == null && contentType != null) {
            extension = extensionFromContentType(contentType);
        }
        return switch (extension == null ? "" : extension) {
            case "mp3", "wav", "flac", "m4a", "mp4", "ogg", "oga", "opus", "aiff", "aif", "aifc", "aac" -> extension;
            default -> null;
        };
    }

    private String extensionFromFilename(String filenameOrFormat) {
        if (filenameOrFormat == null || filenameOrFormat.isBlank()) {
            return null;
        }
        String normalized = filenameOrFormat.trim().toLowerCase(Locale.ROOT);
        int dotIndex = normalized.lastIndexOf('.');
        return dotIndex >= 0 && dotIndex < normalized.length() - 1
                ? normalized.substring(dotIndex + 1)
                : normalized;
    }

    private String extensionFromContentType(String contentType) {
        return switch (contentType.toLowerCase(Locale.ROOT)) {
            case "audio/mpeg", "audio/mp3" -> "mp3";
            case "audio/wav", "audio/x-wav", "audio/wave" -> "wav";
            case "audio/flac", "audio/x-flac" -> "flac";
            case "audio/mp4", "audio/x-m4a" -> "m4a";
            case "audio/ogg" -> "ogg";
            case "audio/opus" -> "opus";
            case "audio/aac", "audio/aacp" -> "aac";
            case "audio/aiff", "audio/x-aiff" -> "aiff";
            default -> null;
        };
    }

    private void deleteTemporaryFile(Path temporaryFile) {
        if (temporaryFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            log.warn("Failed to delete temporary audio file");
        }
    }

    private I18nBusinessException invalidUploadedAudio() {
        return new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.AUDIO_FILE_INVALID);
    }
}
