package com.tingyao.ai.newapi.domain.checkin;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplayConstants;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettingService;
import com.tingyao.ai.newapi.domain.billing.display.BillingDisplaySettings;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.entity.CheckinEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.checkin.repository.CheckinRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.log.entity.LogEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.log.repository.LogRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinResultView;
import com.tingyao.ai.newapi.web.dto.checkin.CheckinStatusView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckinServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-07-22T10:00:00Z"), ZoneOffset.UTC);
    private CheckinRepository checkinRepository;
    private UserRepository userRepository;
    private LogRepository logRepository;
    private OptionService optionService;
    private CheckinService checkinService;

    @BeforeEach
    void setUp() {
        checkinRepository = mock(CheckinRepository.class);
        userRepository = mock(UserRepository.class);
        logRepository = mock(LogRepository.class);
        optionService = mock(OptionService.class);
        BillingDisplaySettingService billingDisplaySettingService = mock(BillingDisplaySettingService.class);

        when(checkinRepository.isPersistenceAvailable()).thenReturn(true);
        when(userRepository.isPersistenceAvailable()).thenReturn(true);
        when(logRepository.isPersistenceAvailable()).thenReturn(true);
        when(optionService.getValue("checkin_setting.enabled")).thenReturn(Optional.of("true"));
        when(optionService.getValue("checkin_setting.min_quota")).thenReturn(Optional.of("2000"));
        when(optionService.getValue("checkin_setting.max_quota")).thenReturn(Optional.of("2000"));
        when(billingDisplaySettingService.getSettings()).thenReturn(new BillingDisplaySettings(
                true,
                BillingDisplayConstants.DISPLAY_TYPE_USD,
                1D,
                500000D
        ));

        checkinService = new CheckinService(
                checkinRepository,
                userRepository,
                logRepository,
                optionService,
                billingDisplaySettingService,
                clock
        );
    }

    @Test
    void getStatusReturnsMonthlyRecordsAndAllTimeStatistics() {
        CheckinEntity currentMonthCheckin = new CheckinEntity();
        currentMonthCheckin.setCheckinDate("2026-07-21");
        currentMonthCheckin.setQuotaAwarded(1500);
        when(checkinRepository.listByUserIdAndDateRange(7, "2026-07-01", "2026-07-31"))
                .thenReturn(List.of(currentMonthCheckin));
        when(checkinRepository.hasCheckedInOn(7, "2026-07-22")).thenReturn(true);
        when(checkinRepository.countByUserId(7)).thenReturn(3L);
        when(checkinRepository.sumQuotaByUserId(7)).thenReturn(4500L);

        CheckinStatusView statusView = checkinService.getStatus(7, "2026-07");

        assertThat(statusView.isEnabled()).isTrue();
        assertThat(statusView.getMinQuota()).isEqualTo(2000);
        assertThat(statusView.getMaxQuota()).isEqualTo(2000);
        assertThat(statusView.getStats().getTotalQuota()).isEqualTo(4500L);
        assertThat(statusView.getStats().getTotalCheckins()).isEqualTo(3L);
        assertThat(statusView.getStats().isCheckedInToday()).isTrue();
        assertThat(statusView.getStats().getRecords()).hasSize(1);
        assertThat(statusView.getStats().getRecords().getFirst().getCheckinDate()).isEqualTo("2026-07-21");
    }

    @Test
    void performCheckinCreatesRecordIncreasesQuotaAndWritesSystemLog() {
        when(checkinRepository.hasCheckedInOn(7, "2026-07-22")).thenReturn(false);
        when(checkinRepository.insert(any(CheckinEntity.class))).thenReturn(true);
        when(userRepository.increaseQuota(7, 2000)).thenReturn(true);

        CheckinResultView resultView = checkinService.performCheckin(7, "alice");

        assertThat(resultView.getQuotaAwarded()).isEqualTo(2000);
        assertThat(resultView.getCheckinDate()).isEqualTo("2026-07-22");
        ArgumentCaptor<CheckinEntity> checkinCaptor = ArgumentCaptor.forClass(CheckinEntity.class);
        ArgumentCaptor<LogEntity> logCaptor = ArgumentCaptor.forClass(LogEntity.class);
        verify(checkinRepository).insert(checkinCaptor.capture());
        verify(logRepository).insert(logCaptor.capture());
        assertThat(checkinCaptor.getValue().getUserId()).isEqualTo(7);
        assertThat(checkinCaptor.getValue().getCreatedAt()).isEqualTo(1784714400L);
        assertThat(logCaptor.getValue().getType()).isEqualTo(4);
        assertThat(logCaptor.getValue().getContent()).isEqualTo("用户签到，获得额度 ＄0.004000 额度");
    }

    @Test
    void performCheckinRejectsRepeatedDailyRequestBeforeWritingData() {
        when(checkinRepository.hasCheckedInOn(7, "2026-07-22")).thenReturn(true);

        assertThatThrownBy(() -> checkinService.performCheckin(7, "alice"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("今日已签到");

        verify(checkinRepository, never()).insert(any(CheckinEntity.class));
        verify(userRepository, never()).increaseQuota(7, 2000);
    }

    @Test
    void getStatusRejectsWhenCheckinIsDisabled() {
        when(optionService.getValue("checkin_setting.enabled")).thenReturn(Optional.of("false"));

        assertThatThrownBy(() -> checkinService.getStatus(7, "2026-07"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("签到功能未启用");
    }
}
