package com.tingyao.ai.newapi.domain.checkin;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.billing.display.QuotaDisplayFormatter;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.entity.CheckinEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.repository.CheckinRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinRecordView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinResultView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatsView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatusView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** 每日签到业务编排 */
@Service
public class CheckinService {

    private static final Logger log = LoggerFactory.getLogger(CheckinService.class);
    private static final String OPTION_ENABLED = "checkin_setting.enabled";
    private static final String OPTION_MIN_QUOTA = "checkin_setting.min_quota";
    private static final String OPTION_MAX_QUOTA = "checkin_setting.max_quota";
    private static final int LOG_TYPE_SYSTEM = 4;

    private final CheckinRepository checkinRepository;
    private final UserRepository userRepository;
    private final LogRepository logRepository;
    private final OptionService optionService;
    private final BillingDisplaySettingService billingDisplaySettingService;
    private final Clock clock;

    public CheckinService(CheckinRepository checkinRepository,
                          UserRepository userRepository,
                          LogRepository logRepository,
                          OptionService optionService,
                          BillingDisplaySettingService billingDisplaySettingService,
                          Clock clock) {
        this.checkinRepository = checkinRepository;
        this.userRepository = userRepository;
        this.logRepository = logRepository;
        this.optionService = optionService;
        this.billingDisplaySettingService = billingDisplaySettingService;
        this.clock = clock;
    }

    /** 汇总指定月份签到状态 */
    public CheckinStatusView getStatus(Integer userId, String month) {
        CheckinSetting setting = requireEnabledSetting();
        ensurePersistenceAvailable();

        // Go 使用 YYYY-MM 字符串边界查询，保留同样的月份兼容行为。
        String currentMonth = YearMonth.now(clock).toString();
        String targetMonth = month == null || month.isBlank() ? currentMonth : month.trim();
        List<CheckinEntity> checkins = checkinRepository.listByUserIdAndDateRange(
                userId,
                targetMonth + "-01",
                targetMonth + "-31"
        );
        List<CheckinRecordView> records = toRecordViews(checkins);
        String today = LocalDate.now(clock).toString();

        CheckinStatsView stats = new CheckinStatsView(
                checkinRepository.sumQuotaByUserId(userId),
                checkinRepository.countByUserId(userId),
                records.size(),
                checkinRepository.hasCheckedInOn(userId, today),
                records
        );
        return new CheckinStatusView(true, setting.getMinQuota(), setting.getMaxQuota(), stats);
    }

    /** 原子写入签到、额度和系统日志 */
    @Transactional
    public CheckinResultView performCheckin(Integer userId, String username) {
        CheckinSetting setting = requireEnabledSetting();
        ensurePersistenceAvailable();

        String today = LocalDate.now(clock).toString();
        // 预检查用于返回明确提示，联合唯一索引仍是并发防重的最终保障。
        if (checkinRepository.hasCheckedInOn(userId, today)) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "今日已签到");
        }

        int quotaAwarded = selectQuotaAward(setting);
        CheckinEntity checkinEntity = new CheckinEntity();
        checkinEntity.setUserId(userId);
        checkinEntity.setCheckinDate(today);
        checkinEntity.setQuotaAwarded(quotaAwarded);
        checkinEntity.setCreatedAt(Instant.now(clock).getEpochSecond());

        try {
            // 先落签到记录，后续任一写入失败时由事务整体回滚。
            if (!checkinRepository.insert(checkinEntity)) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "签到失败，请稍后重试");
            }
        } catch (DuplicateKeyException exception) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "签到失败，请稍后重试");
        }

        if (!userRepository.increaseQuota(userId, quotaAwarded)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "签到失败：更新额度出错");
        }

        // 系统日志与额度更新同属本地事务，便于用户回溯奖励来源。
        recordSystemLog(userId, username, quotaAwarded);
        log.info("Daily check-in completed, userId={}, quotaAwarded={}, checkinDate={}",
                userId, quotaAwarded, today);
        return new CheckinResultView(quotaAwarded, today);
    }

    private CheckinSetting requireEnabledSetting() {
        // 配置键与 Go 的 checkin_setting 分层配置保持一致。
        boolean enabled = optionService.getValue(OPTION_ENABLED)
                .map(this::parseBoolean)
                .orElse(false);
        if (!enabled) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "签到功能未启用");
        }
        return new CheckinSetting(
                readQuotaOption(OPTION_MIN_QUOTA, 1000),
                readQuotaOption(OPTION_MAX_QUOTA, 10000)
        );
    }

    private boolean parseBoolean(String value) {
        return "true".equalsIgnoreCase(value == null ? "" : value.trim()) || "1".equals(value == null ? "" : value.trim());
    }

    /** 配置错误不能产生不可预期奖励 */
    private int readQuotaOption(String key, int defaultValue) {
        String value = optionService.getValue(key).orElse(String.valueOf(defaultValue));
        try {
            int quota = Integer.parseInt(value.trim());
            if (quota < 0) {
                throw new NumberFormatException("negative quota");
            }
            return quota;
        } catch (NumberFormatException exception) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Check-in configuration is invalid");
        }
    }

    /** 签到依赖同一主库持久化 */
    private void ensurePersistenceAvailable() {
        if (checkinRepository.isPersistenceAvailable()
                && userRepository.isPersistenceAvailable()
                && logRepository.isPersistenceAvailable()) {
            return;
        }
        throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Check-in persistence is not available");
    }

    private int selectQuotaAward(CheckinSetting setting) {
        // 上下界相等或倒置时按 Go 行为固定使用最小额度。
        if (setting.getMaxQuota() <= setting.getMinQuota()) {
            return setting.getMinQuota();
        }
        return ThreadLocalRandom.current().nextInt(setting.getMinQuota(), setting.getMaxQuota() + 1);
    }

    /** 只输出前端允许展示的字段 */
    private List<CheckinRecordView> toRecordViews(List<CheckinEntity> checkins) {
        List<CheckinRecordView> records = new ArrayList<>();
        for (CheckinEntity checkin : checkins) {
            records.add(new CheckinRecordView(
                    checkin.getCheckinDate(),
                    checkin.getQuotaAwarded() == null ? 0 : checkin.getQuotaAwarded()
            ));
        }
        return records;
    }

    /** 使用系统日志类型保留奖励审计记录 */
    private void recordSystemLog(Integer userId, String username, int quotaAwarded) {
        LogEntity logEntity = new LogEntity();
        logEntity.setUserId(userId);
        logEntity.setTokenId(0);
        logEntity.setChannelId(0);
        logEntity.setType(LOG_TYPE_SYSTEM);
        logEntity.setUsername(username);
        logEntity.setContent("用户签到，获得额度 " + formatQuota(quotaAwarded));
        logEntity.setQuota(0);
        logEntity.setPromptTokens(0);
        logEntity.setCompletionTokens(0);
        logEntity.setUseTime(0);
        logEntity.setIsStream(false);
        logEntity.setCreatedAt(Instant.now(clock).getEpochSecond());
        logRepository.insert(logEntity);
    }

    /** 日志额度展示遵循当前账单展示配置 */
    private String formatQuota(int quota) {
        BillingDisplaySettings settings = billingDisplaySettingService.getSettings();
        return QuotaDisplayFormatter.formatLogQuota(quota, settings);
    }
}
