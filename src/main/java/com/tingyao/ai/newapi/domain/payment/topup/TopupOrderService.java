package com.tingyao.ai.newapi.domain.payment.topup;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.payment.constant.PaymentProviderConstants;
import com.tingyao.ai.newapi.domain.payment.compliance.PaymentComplianceService;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.topup.config.MockTopupSettingsService;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockPaymentSession;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupCheckout;
import com.tingyao.ai.newapi.domain.payment.topup.model.MockTopupOrderResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupCompletionResult;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
public class TopupOrderService {

    private static final Logger LOGGER = LoggerFactory.getLogger(TopupOrderService.class);

    private final PaymentComplianceService paymentComplianceService;
    private final MockTopupSettingsService mockTopupSettingsService;
    private final TopupPricingService topupPricingService;
    private final MockPaymentSessionService mockPaymentSessionService;
    private final TopupRepository topupRepository;
    private final UserRepository userRepository;
    private final TopupLogService topupLogService;

    public TopupOrderService(PaymentComplianceService paymentComplianceService,
                             MockTopupSettingsService mockTopupSettingsService,
                             TopupPricingService topupPricingService,
                             MockPaymentSessionService mockPaymentSessionService,
                             TopupRepository topupRepository,
                             UserRepository userRepository,
                             TopupLogService topupLogService) {
        this.paymentComplianceService = paymentComplianceService;
        this.mockTopupSettingsService = mockTopupSettingsService;
        this.topupPricingService = topupPricingService;
        this.mockPaymentSessionService = mockPaymentSessionService;
        this.topupRepository = topupRepository;
        this.userRepository = userRepository;
        this.topupLogService = topupLogService;
    }

    public TopupPricing previewMockOrder(long requestedAmount, String userGroup) {
        requireMockPaymentAvailable();
        return topupPricingService.calculate(requestedAmount, userGroup);
    }

    @Transactional
    public MockTopupOrderResult createMockOrder(Integer userId, long requestedAmount, String userGroup) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        TopupPricing pricing = previewMockOrder(requestedAmount, userGroup);
        // 会话只关联本地订单，不携带或伪造任何第三方支付凭据。
        MockPaymentSession paymentSession = mockPaymentSessionService.createSession(userId);
        TopupEntity topupEntity = buildPendingOrder(userId, pricing, paymentSession);
        topupRepository.insert(topupEntity);

        LOGGER.info("Mock topup order created, userId={}, tradeNo={}, money={}",
                userId, paymentSession.getTradeNo(), pricing.getMoney());
        return new MockTopupOrderResult(
                paymentSession.getTradeNo(),
                paymentSession.getSessionId(),
                TopupOrderStatus.PENDING.getValue(),
                pricing.getMoney()
        );
    }

    @Transactional
    public TopupCompletionResult completeMockOrder(String tradeNo, Integer administratorId, String clientIp) {
        if (administratorId == null || administratorId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Administrator authentication required");
        }
        requirePersistence();
        TopupEntity topupEntity = findOrder(tradeNo);
        ensureMockOrder(topupEntity);
        if (TopupOrderStatus.SUCCESS.getValue().equals(topupEntity.getStatus())) {
            return new TopupCompletionResult(true, 0);
        }
        if (!TopupOrderStatus.PENDING.getValue().equals(topupEntity.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Topup order is not pending");
        }

        int creditedQuota = topupPricingService.calculateCreditQuota(topupEntity.getAmount());
        long completedAt = Instant.now().getEpochSecond();
        // 条件更新承担数据库层 CAS；后续步骤失败时事务会回滚订单状态。
        if (!topupRepository.markPendingCompleted(topupEntity.getTradeNo(), completedAt, administratorId)) {
            return resolveConcurrentCompletion(topupEntity.getTradeNo());
        }
        if (!userRepository.increaseQuota(topupEntity.getUserId(), creditedQuota)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Failed to increase user quota");
        }

        // 写入用户日志的对象需反映本次完成后的最终状态。
        topupEntity.setStatus(TopupOrderStatus.SUCCESS.getValue());
        topupEntity.setCompleteTime(completedAt);
        topupEntity.setCompletedBy(administratorId);
        topupLogService.recordMockCompletion(topupEntity, creditedQuota, clientIp);
        LOGGER.info("Mock topup order completed, tradeNo={}, userId={}, administratorId={}, creditedQuota={}",
                topupEntity.getTradeNo(), topupEntity.getUserId(), administratorId, creditedQuota);
        return new TopupCompletionResult(false, creditedQuota);
    }

    /** 以订单状态 CAS、额度写入和日志同事务完成易支付充值结算。 */
    @Transactional
    public TopupCompletionResult completeEpayOrder(EpayCallbackPayload payload, String clientIp) {
        requirePersistence();
        if (payload == null || payload.getServiceTradeNo() == null || payload.getServiceTradeNo().isBlank()) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_NOT_PROVIDED);
        }
        TopupEntity topupEntity = findOrder(payload.getServiceTradeNo());
        if (!PaymentProviderConstants.EPAY.equals(topupEntity.getPaymentProvider())) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_ORDER_STATUS);
        }
        if (TopupOrderStatus.SUCCESS.getValue().equals(topupEntity.getStatus())) {
            return new TopupCompletionResult(true, 0);
        }
        if (!TopupOrderStatus.PENDING.getValue().equals(topupEntity.getStatus())) {
            throw new I18nBusinessException(ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_ORDER_STATUS);
        }

        int creditedQuota = topupPricingService.calculateCreditQuota(topupEntity.getAmount());
        long completedAt = Instant.now().getEpochSecond();
        String actualPaymentMethod = normalizePaymentMethod(payload.getType(), topupEntity.getPaymentMethod());
        // 数据库条件更新是多实例最终裁决，Redis 不参与资金正确性判断。
        if (!topupRepository.markPendingEpayCompleted(
                topupEntity.getTradeNo(), completedAt, actualPaymentMethod)) {
            return resolveConcurrentCompletion(topupEntity.getTradeNo());
        }
        if (!userRepository.increaseQuota(topupEntity.getUserId(), creditedQuota)) {
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.TOPUP_FAILED);
        }

        topupEntity.setStatus(TopupOrderStatus.SUCCESS.getValue());
        topupEntity.setCompleteTime(completedAt);
        topupEntity.setPaymentMethod(actualPaymentMethod);
        topupLogService.recordEpayCompletion(topupEntity, creditedQuota, clientIp);
        LOGGER.info("Epay topup order completed, tradeNo={}, userId={}, paymentMethod={}, creditedQuota={}",
                topupEntity.getTradeNo(), topupEntity.getUserId(), actualPaymentMethod, creditedQuota);
        return new TopupCompletionResult(false, creditedQuota);
    }

    /**
     * 打开本地待结算页，不执行任何支付成功或额度写入。
     * 订单用户与会话标识必须同时匹配。
     */
    public MockTopupCheckout openMockCheckout(Integer userId, String tradeNo, String mockSessionId) {
        if (userId == null || userId <= 0) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Authentication required");
        }
        requirePersistence();
        TopupEntity topupEntity = findOrder(tradeNo);
        ensureMockOrder(topupEntity);
        // 结账页只供订单本人查看，避免会话标识被其他登录用户利用。
        if (!Objects.equals(userId, topupEntity.getUserId())
                || mockSessionId == null
                || !mockSessionId.equals(topupEntity.getMockSessionId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Mock checkout session is invalid");
        }
        LOGGER.info("Mock topup checkout opened, userId={}, tradeNo={}, status={}",
                userId, topupEntity.getTradeNo(), topupEntity.getStatus());
        return new MockTopupCheckout(topupEntity.getTradeNo(), topupEntity.getMoney(), topupEntity.getStatus());
    }

    private void requireMockPaymentAvailable() {
        // 创建订单时同时检查合规和 Mock 开关，已创建订单不受后续开关影响。
        paymentComplianceService.requireConfirmed();
        mockTopupSettingsService.requireEnabled();
        requirePersistence();
    }

    private TopupEntity buildPendingOrder(Integer userId,
                                          TopupPricing pricing,
                                          MockPaymentSession paymentSession) {
        TopupEntity topupEntity = new TopupEntity();
        topupEntity.setUserId(userId);
        topupEntity.setAmount(pricing.getNormalizedAmount());
        topupEntity.setMoney(pricing.getMoney());
        topupEntity.setTradeNo(paymentSession.getTradeNo());
        topupEntity.setPaymentMethod(MockPaymentSessionService.PAYMENT_METHOD);
        topupEntity.setPaymentProvider(MockPaymentSessionService.PAYMENT_PROVIDER);
        topupEntity.setMockSessionId(paymentSession.getSessionId());
        topupEntity.setStatus(TopupOrderStatus.PENDING.getValue());
        topupEntity.setCreateTime(Instant.now().getEpochSecond());
        topupEntity.setCompleteTime(0L);
        return topupEntity;
    }

    private TopupEntity findOrder(String tradeNo) {
        if (tradeNo == null || tradeNo.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Trade number must not be blank");
        }
        return topupRepository.findByTradeNo(tradeNo.trim())
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Topup order was not found"));
    }

    private void ensureMockOrder(TopupEntity topupEntity) {
        if (!MockPaymentSessionService.PAYMENT_PROVIDER.equals(topupEntity.getPaymentProvider())) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Topup order is not a mock payment order");
        }
    }

    private TopupCompletionResult resolveConcurrentCompletion(String tradeNo) {
        // CAS 失败后重新读取，区分另一事务已成功与订单被改为其他终态。
        TopupEntity currentOrder = findOrder(tradeNo);
        if (TopupOrderStatus.SUCCESS.getValue().equals(currentOrder.getStatus())) {
            return new TopupCompletionResult(true, 0);
        }
        throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Topup order is not pending");
    }

    private String normalizePaymentMethod(String actualPaymentMethod, String orderPaymentMethod) {
        if (actualPaymentMethod == null || actualPaymentMethod.isBlank()) {
            return orderPaymentMethod;
        }
        return actualPaymentMethod.trim();
    }

    private void requirePersistence() {
        if (!topupRepository.isPersistenceAvailable()) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Topup persistence is not available");
        }
    }
}
