package com.tingyao.ai.newapi.domain.perf.logfile;

import com.tingyao.ai.newapi.bootstrap.config.NewApiProperties;
import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.web.dto.perf.LogFileCleanupResultView;
import com.tingyao.ai.newapi.web.dto.perf.LogFileInfoView;
import com.tingyao.ai.newapi.web.dto.perf.LogFilesView;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Service
public class LogFileManagementService {

    private static final String CLEANUP_BY_COUNT = "by_count";
    private static final String CLEANUP_BY_DAYS = "by_days";

    private final NewApiProperties newApiProperties;
    private final Clock clock;

    public LogFileManagementService(NewApiProperties newApiProperties, Clock clock) {
        this.newApiProperties = newApiProperties;
        this.clock = clock;
    }

    public LogFilesView listLogFiles() {
        String logDir = normalizeText(newApiProperties.getPerformance().getLogDir());
        if (logDir.isEmpty()) {
            return new LogFilesView("", false, 0, 0L, null, null, null);
        }

        // 统计口径与 Go 响应一致
        List<LogFileInfoView> files = loadLogFiles(logDir);
        long totalSize = 0L;
        Instant oldestTime = null;
        Instant newestTime = null;
        for (LogFileInfoView file : files) {
            totalSize += file.getSize();
            oldestTime = older(oldestTime, file.getModTime());
            newestTime = newer(newestTime, file.getModTime());
        }
        return new LogFilesView(logDir, true, files.size(), totalSize, oldestTime, newestTime, files);
    }

    public LogFileCleanupResultView cleanupLogFiles(String mode, Integer value) {
        validateCleanupRequest(mode, value);
        String logDir = normalizeText(newApiProperties.getPerformance().getLogDir());
        if (logDir.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "log directory not configured");
        }

        // 参数先校验，避免误删
        List<LogFileInfoView> files = loadLogFiles(logDir);
        List<LogFileInfoView> deleteTargets = selectDeleteTargets(logDir, files, mode, value);
        return deleteFiles(logDir, deleteTargets);
    }

    private List<LogFileInfoView> loadLogFiles(String logDir) {
        Path logDirPath = Path.of(logDir);
        try (Stream<Path> stream = Files.list(logDirPath)) {
            List<LogFileInfoView> files = new ArrayList<>();
            stream.forEach(path -> collectLogFile(path, files));
            // Go 按文件名降序
            files.sort(Comparator.comparing(LogFileInfoView::getName).reversed());
            return files;
        } catch (IOException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, exception.getMessage());
        }
    }

    private void collectLogFile(Path path, List<LogFileInfoView> files) {
        if (Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        String fileName = path.getFileName().toString();
        // 只识别 Go 约定日志名
        if (!fileName.startsWith("oneapi-") || !fileName.endsWith(".log")) {
            return;
        }
        try {
            files.add(new LogFileInfoView(fileName, Files.size(path), Files.getLastModifiedTime(path).toInstant()));
        } catch (IOException ignored) {
            // Go 读取单文件信息失败时跳过
        }
    }

    private List<LogFileInfoView> selectDeleteTargets(String logDir,
                                                      List<LogFileInfoView> files,
                                                      String mode,
                                                      int value) {
        List<LogFileInfoView> deleteTargets = new ArrayList<>();
        if (CLEANUP_BY_COUNT.equals(mode)) {
            // 文件名降序后保留前 N 个
            for (int index = value; index < files.size(); index++) {
                addIfNotActive(logDir, deleteTargets, files.get(index));
            }
            return deleteTargets;
        }

        // by_days 删除早于 cutoff 的文件
        Instant cutoff = clock.instant().minus(value, ChronoUnit.DAYS);
        for (LogFileInfoView file : files) {
            if (file.getModTime().isBefore(cutoff)) {
                addIfNotActive(logDir, deleteTargets, file);
            }
        }
        return deleteTargets;
    }

    private LogFileCleanupResultView deleteFiles(String logDir, List<LogFileInfoView> deleteTargets) {
        int deletedCount = 0;
        long freedBytes = 0L;
        List<String> failedFiles = new ArrayList<>();
        // 单文件失败不阻断后续删除
        for (LogFileInfoView file : deleteTargets) {
            Path path = resolveInsideLogDir(logDir, file.getName());
            try {
                Files.delete(path);
                deletedCount++;
                freedBytes += file.getSize();
            } catch (IOException exception) {
                failedFiles.add(file.getName());
            }
        }
        return new LogFileCleanupResultView(deletedCount, freedBytes, failedFiles);
    }

    private void addIfNotActive(String logDir, List<LogFileInfoView> deleteTargets, LogFileInfoView file) {
        Path path = resolveInsideLogDir(logDir, file.getName());
        // 当前活动日志不可删除
        if (isActiveLogPath(path)) {
            return;
        }
        deleteTargets.add(file);
    }

    private Path resolveInsideLogDir(String logDir, String fileName) {
        Path basePath = Path.of(logDir).toAbsolutePath().normalize();
        Path candidatePath = basePath.resolve(fileName).normalize();
        if (!candidatePath.startsWith(basePath)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid log file path");
        }
        return candidatePath;
    }

    private boolean isActiveLogPath(Path path) {
        String currentLogPath = normalizeText(newApiProperties.getPerformance().getCurrentLogPath());
        if (currentLogPath.isEmpty()) {
            return false;
        }
        return path.equals(Path.of(currentLogPath).toAbsolutePath().normalize());
    }

    private void validateCleanupRequest(String mode, Integer value) {
        if (!CLEANUP_BY_COUNT.equals(mode) && !CLEANUP_BY_DAYS.equals(mode)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid mode, must be by_count or by_days");
        }
        if (value == null || value < 1) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "invalid value, must be a positive integer");
        }
    }

    private Instant older(Instant current, Instant candidate) {
        return current == null || candidate.isBefore(current) ? candidate : current;
    }

    private Instant newer(Instant current, Instant candidate) {
        return current == null || candidate.isAfter(current) ? candidate : current;
    }

    private String normalizeText(String value) {
        return value == null ? "" : value.trim();
    }
}
