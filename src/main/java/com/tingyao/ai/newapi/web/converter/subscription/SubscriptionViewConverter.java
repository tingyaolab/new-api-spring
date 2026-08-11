package com.tingyao.ai.newapi.web.converter.subscription;

import com.tingyao.ai.newapi.domain.subscription.self.SubscriptionSelfResult;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.SubscriptionPlanEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.subscription.entity.UserSubscriptionEntity;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanPayload;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanRecordView;
import com.tingyao.ai.newapi.web.dto.subscription.plan.SubscriptionPlanView;
import com.tingyao.ai.newapi.web.dto.subscription.self.SubscriptionRecordView;
import com.tingyao.ai.newapi.web.dto.subscription.self.SubscriptionSelfView;
import com.tingyao.ai.newapi.web.dto.subscription.self.UserSubscriptionView;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** 集中处理订阅持久化对象与接口对象之间的转换。 */
@Component
public class SubscriptionViewConverter {

    public SubscriptionPlanEntity toPlanEntity(SubscriptionPlanPayload payload) {
        SubscriptionPlanPayload source = payload == null ? new SubscriptionPlanPayload() : payload;
        SubscriptionPlanEntity entity = new SubscriptionPlanEntity();
        entity.setTitle(orEmpty(source.getTitle()));
        entity.setSubtitle(orEmpty(source.getSubtitle()));
        entity.setPriceAmount(source.getPriceAmount() == null ? BigDecimal.ZERO : source.getPriceAmount());
        entity.setCurrency(orEmpty(source.getCurrency()));
        entity.setDurationUnit(orEmpty(source.getDurationUnit()));
        entity.setDurationValue(orZero(source.getDurationValue()));
        entity.setCustomSeconds(orZero(source.getCustomSeconds()));
        entity.setEnabled(Boolean.TRUE.equals(source.getEnabled()));
        entity.setSortOrder(orZero(source.getSortOrder()));
        entity.setAllowBalancePay(source.getAllowBalancePay());
        entity.setAllowWalletOverflow(source.getAllowWalletOverflow());
        entity.setStripePriceId(orEmpty(source.getStripePriceId()));
        entity.setCreemProductId(orEmpty(source.getCreemProductId()));
        entity.setWaffoPancakeProductId(orEmpty(source.getWaffoPancakeProductId()));
        entity.setMaxPurchasePerUser(orZero(source.getMaxPurchasePerUser()));
        entity.setUpgradeGroup(orEmpty(source.getUpgradeGroup()));
        entity.setDowngradeGroup(orEmpty(source.getDowngradeGroup()));
        entity.setTotalAmount(orZero(source.getTotalAmount()));
        entity.setQuotaResetPeriod(orEmpty(source.getQuotaResetPeriod()));
        entity.setQuotaResetCustomSeconds(orZero(source.getQuotaResetCustomSeconds()));
        return entity;
    }

    public SubscriptionPlanView toPlanView(SubscriptionPlanEntity entity) {
        SubscriptionPlanView view = new SubscriptionPlanView();
        view.setId(entity.getId());
        view.setTitle(entity.getTitle());
        view.setSubtitle(entity.getSubtitle());
        view.setPriceAmount(entity.getPriceAmount());
        view.setCurrency(entity.getCurrency());
        view.setDurationUnit(entity.getDurationUnit());
        view.setDurationValue(entity.getDurationValue());
        view.setCustomSeconds(entity.getCustomSeconds());
        view.setEnabled(entity.getEnabled());
        view.setSortOrder(entity.getSortOrder());
        view.setAllowBalancePay(entity.getAllowBalancePay());
        view.setAllowWalletOverflow(entity.getAllowWalletOverflow());
        view.setStripePriceId(entity.getStripePriceId());
        view.setCreemProductId(entity.getCreemProductId());
        view.setWaffoPancakeProductId(entity.getWaffoPancakeProductId());
        view.setMaxPurchasePerUser(entity.getMaxPurchasePerUser());
        view.setUpgradeGroup(entity.getUpgradeGroup());
        view.setDowngradeGroup(entity.getDowngradeGroup());
        view.setTotalAmount(entity.getTotalAmount());
        view.setQuotaResetPeriod(entity.getQuotaResetPeriod());
        view.setQuotaResetCustomSeconds(entity.getQuotaResetCustomSeconds());
        view.setCreatedAt(entity.getCreatedAt());
        view.setUpdatedAt(entity.getUpdatedAt());
        return view;
    }

    public List<SubscriptionPlanRecordView> toPlanRecords(List<SubscriptionPlanEntity> entities) {
        List<SubscriptionPlanRecordView> records = new ArrayList<>(entities.size());
        for (SubscriptionPlanEntity entity : entities) {
            records.add(new SubscriptionPlanRecordView(toPlanView(entity)));
        }
        return records;
    }

    public SubscriptionSelfView toSelfView(SubscriptionSelfResult result) {
        return new SubscriptionSelfView(
                result.getBillingPreference().getValue(),
                toSubscriptionRecords(result.getActiveSubscriptions()),
                toSubscriptionRecords(result.getAllSubscriptions())
        );
    }

    public List<SubscriptionRecordView> toSubscriptionRecords(List<UserSubscriptionEntity> entities) {
        List<SubscriptionRecordView> records = new ArrayList<>(entities.size());
        for (UserSubscriptionEntity entity : entities) {
            records.add(new SubscriptionRecordView(toSubscriptionView(entity)));
        }
        return records;
    }

    private UserSubscriptionView toSubscriptionView(UserSubscriptionEntity entity) {
        UserSubscriptionView view = new UserSubscriptionView();
        view.setId(entity.getId());
        view.setUserId(entity.getUserId());
        view.setPlanId(entity.getPlanId());
        view.setAmountTotal(orZero(entity.getAmountTotal()));
        view.setAmountUsed(orZero(entity.getAmountUsed()));
        view.setStartTime(orZero(entity.getStartTime()));
        view.setEndTime(orZero(entity.getEndTime()));
        view.setStatus(orEmpty(entity.getStatus()));
        view.setSource(orEmpty(entity.getSource()));
        view.setLastResetTime(orZero(entity.getLastResetTime()));
        view.setNextResetTime(orZero(entity.getNextResetTime()));
        view.setUpgradeGroup(orEmpty(entity.getUpgradeGroup()));
        view.setPrevUserGroup(orEmpty(entity.getPrevUserGroup()));
        view.setDowngradeGroup(orEmpty(entity.getDowngradeGroup()));
        view.setAllowWalletOverflow(Boolean.TRUE.equals(entity.getAllowWalletOverflow()));
        view.setCreatedAt(orZero(entity.getCreatedAt()));
        view.setUpdatedAt(orZero(entity.getUpdatedAt()));
        return view;
    }

    private String orEmpty(String value) {
        return value == null ? "" : value;
    }

    private int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private long orZero(Long value) {
        return value == null ? 0L : value;
    }
}
