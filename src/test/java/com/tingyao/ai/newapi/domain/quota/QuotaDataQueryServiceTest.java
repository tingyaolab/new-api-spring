package com.tingyao.ai.newapi.domain.quota;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.entity.QuotaDataEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.projection.FlowQuotaDataRow;
import com.tingyao.ai.newapi.infrastructure.persistence.quota.repository.QuotaDataRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QuotaDataQueryServiceTest {

    private final QuotaDataRepository quotaDataRepository = mock(QuotaDataRepository.class);
    private final QuotaDataQueryService quotaDataQueryService = new QuotaDataQueryService(quotaDataRepository);

    @Test
    void listAllQuotaDataUsesGoTimeDefaultsAndTrimmedUsername() {
        QuotaDataEntity row = quotaRow();
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);
        when(quotaDataRepository.listAllQuotaDates(0L, 0L, "alice")).thenReturn(List.of(row));

        // 缺省时间必须进入 SQL
        var result = quotaDataQueryService.listAllQuotaData(null, null, " alice ");

        verify(quotaDataRepository).listAllQuotaDates(0L, 0L, "alice");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getUsername()).isEqualTo("alice");
    }

    @Test
    void listSelfQuotaDataRejectsRangeOverOneMonth() {
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);

        // 30 天文案对齐前端
        assertThatThrownBy(() -> quotaDataQueryService.listSelfQuotaData(7, 100L, 2_592_101L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("时间跨度不能超过 1 个月");
    }

    @Test
    void listFlowQuotaDataDispatchesRootRole() {
        FlowQuotaDataRow row = flowRow();
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);
        when(quotaDataRepository.listRootFlowQuotaData(100L, 200L, "alice")).thenReturn(List.of(row));

        // Root 保留完整维度
        var result = quotaDataQueryService.listFlowQuotaData(100L, 200L, " alice ", 1, AuthConstants.ROLE_ROOT_USER);

        verify(quotaDataRepository).listRootFlowQuotaData(100L, 200L, "alice");
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTokenName()).isEqualTo("main-key");
    }

    @Test
    void listFlowQuotaDataDispatchesAdminRole() {
        FlowQuotaDataRow row = flowRow();
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);
        when(quotaDataRepository.listAdminFlowQuotaData(100L, 200L, "")).thenReturn(List.of(row));

        // Admin 隐藏令牌节点
        quotaDataQueryService.listFlowQuotaData(100L, 200L, " ", 1, AuthConstants.ROLE_ADMIN_USER);

        verify(quotaDataRepository).listAdminFlowQuotaData(100L, 200L, "");
    }

    @Test
    void listSelfFlowQuotaDataDispatchesCommonRole() {
        FlowQuotaDataRow row = flowRow();
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);
        when(quotaDataRepository.listSelfFlowQuotaData(100L, 200L, 7)).thenReturn(List.of(row));

        // 自查固定普通用户视图
        quotaDataQueryService.listSelfFlowQuotaData(7, 100L, 200L);

        verify(quotaDataRepository).listSelfFlowQuotaData(100L, 200L, 7);
    }

    @Test
    void listFlowQuotaDataRejectsInvalidStartTimestamp() {
        when(quotaDataRepository.isPersistenceAvailable()).thenReturn(true);

        // Flow 缺时间直接失败
        assertThatThrownBy(() -> quotaDataQueryService.listFlowQuotaData(null, 200L, "", 7, AuthConstants.ROLE_COMMON_USER))
                .isInstanceOf(BusinessException.class)
                .hasMessage("invalid start_timestamp");
    }

    private QuotaDataEntity quotaRow() {
        QuotaDataEntity row = new QuotaDataEntity();
        row.setId(0);
        row.setUserId(1);
        row.setUsername("alice");
        row.setModelName("gpt-4o");
        row.setTokenId(0);
        row.setChannelId(0);
        row.setNodeName("");
        row.setUseGroup("");
        row.setTokenUsed(10);
        row.setCount(1);
        row.setQuota(20);
        row.setCreatedAt(100L);
        return row;
    }

    private FlowQuotaDataRow flowRow() {
        FlowQuotaDataRow row = new FlowQuotaDataRow();
        row.setUserId(1);
        row.setUsername("alice");
        row.setNodeName("node-a");
        row.setTokenId(10);
        row.setTokenName("main-key");
        row.setUseGroup("default");
        row.setChannelId(2);
        row.setChannelName("openai");
        row.setModelName("gpt-4o");
        row.setTokenUsed(30);
        row.setCount(2);
        row.setQuota(60);
        return row;
    }
}
