package com.tingyao.ai.newapi.domain.payment.epay;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.payment.constant.PaymentProviderConstants;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettingsResolver;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayCallbackPayload;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPaymentForm;
import com.tingyao.ai.newapi.domain.payment.epay.model.EpayPurchaseRequest;
import com.tingyao.ai.newapi.domain.payment.epay.protocol.EpayProtocolClient;
import com.tingyao.ai.newapi.domain.payment.topup.TopupOrderService;
import com.tingyao.ai.newapi.domain.payment.topup.TopupPricingService;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupOrderStatus;
import com.tingyao.ai.newapi.domain.payment.topup.model.TopupPricing;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.entity.TopupEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.topup.repository.TopupRepository;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Map;
import java.util.Optional;

/** 编排易支付钱包金额预览、下单与异步结算。 */
@Service
public class EpayTopupService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EpayTopupService.class);

    private final EpaySettingsResolver settingsResolver;
    private final EpayProtocolClient protocolClient;
    private final EpayPaymentUrlBuilder paymentUrlBuilder;
    private final EpayTradeNumberGenerator tradeNumberGenerator;
    private final TopupPricingService topupPricingService;
    private final TopupRepository topupRepository;
    private final TopupOrderService topupOrderService;
    private final Clock clock;

    public EpayTopupService(EpaySettingsResolver settingsResolver,
                            EpayProtocolClient protocolClient,
                            EpayPaymentUrlBuilder paymentUrlBuilder,
                            EpayTradeNumberGenerator tradeNumberGenerator,
                            TopupPricingService topupPricingService,
                            TopupRepository topupRepository,
                            TopupOrderService topupOrderService,
                            Clock clock) {
        this.settingsResolver = settingsResolver;
        this.protocolClient = protocolClient;
        this.paymentUrlBuilder = paymentUrlBuilder;
        this.tradeNumberGenerator = tradeNumberGenerator;
        this.topupPricingService = topupPricingService;
        this.topupRepository = topupRepository;
        this.topupOrderService = topupOrderService;
        this.clock = clock;
    }

    public boolean isOnlineTopupEnabled() {
        return settingsResolver.isOnlineTopupEnabled();
    }

    public Optional<EpaySettings> findOnlineTopupSettings() {
        return settingsResolver.findOnlineTopupSettings();
    }

    public TopupPricing preview(long requestedAmount, String userGroup) {
        EpaySettings settings = settingsResolver.resolveForTopup();
        TopupPricing pricing = calculatePricing(settings, requestedAmount, userGroup);
        // Go 的金额预览对 0.01 使用严格大于，下单则允许恰好 0.01。
        if (pricing.getMoney().compareTo(new BigDecimal("0.01")) <= 0) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.TOPUP_MONEY_TOO_LOW);
        }
        return pricing;
    }

    public EpayPaymentForm createPayment(Integer userId,
                                         long requestedAmount,
                                         String userGroup,
                                         String paymentMethod) {
        validateUser(userId);
        EpaySettings settings = settingsResolver.resolveForTopup();
        if (!settings.supportsPaymentMethod(paymentMethod)) {
            throw new I18nBusinessException(
                    ErrorCode.INVALID_ARGUMENT, I18nMessageKeys.PAYMENT_METHOD_NOT_EXISTS);
        }

        TopupPricing pricing = calculatePricing(settings, requestedAmount, userGroup);
        String tradeNo = tradeNumberGenerator.createTopupTradeNo(userId);
        EpayPurchaseRequest purchaseRequest = new EpayPurchaseRequest(
                paymentMethod.trim(),
                tradeNo,
                "TUC" + requestedAmount,
                pricing.getMoney(),
                paymentUrlBuilder.buildWalletNotifyUrl(settings),
                paymentUrlBuilder.buildWalletReturnUrl(settings)
        );

        // Go 钱包链先生成签名表单，再持久化 pending 订单。
        EpayPaymentForm paymentForm;
        try {
            paymentForm = protocolClient.createPaymentForm(settings, purchaseRequest);
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to create Epay topup form, userId={}, tradeNo={}, paymentMethod={}",
                    userId, tradeNo, paymentMethod, exception);
            throw new I18nBusinessException(ErrorCode.BAD_GATEWAY, I18nMessageKeys.PAYMENT_START_FAILED);
        }

        TopupEntity order = buildPendingOrder(userId, pricing, tradeNo, paymentMethod.trim());
        try {
            topupRepository.insert(order);
        } catch (RuntimeException exception) {
            LOGGER.error("Failed to create Epay topup order, userId={}, tradeNo={}, paymentMethod={}",
                    userId, tradeNo, paymentMethod, exception);
            throw new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.PAYMENT_CREATE_FAILED);
        }

        LOGGER.info("Epay topup order created, userId={}, tradeNo={}, paymentMethod={}, money={}",
                userId, tradeNo, paymentMethod, pricing.getMoney());
        return paymentForm;
    }

    /** 钱包回调只在本地事务提交后确认 success，使支付平台可重试失败结算。 */
    public boolean handleNotify(Map<String, String> parameters, String clientIp) {
        String tradeNo = safe(parameters, "out_trade_no");
        try {
            EpaySettings settings = settingsResolver.resolveForTopup();
            Optional<EpayCallbackPayload> verified = protocolClient.verifyCallback(
                    parameters, settings.getMerchantKey());
            if (verified.isEmpty()) {
                LOGGER.warn("Epay topup callback signature rejected, tradeNo={}, clientIp={}", tradeNo, clientIp);
                return false;
            }
            EpayCallbackPayload payload = verified.get();
            if (!EpayProtocolClient.TRADE_SUCCESS.equals(payload.getTradeStatus())) {
                LOGGER.info("Epay topup callback ignored, tradeNo={}, tradeStatus={}, clientIp={}",
                        payload.getServiceTradeNo(), payload.getTradeStatus(), clientIp);
                return true;
            }
            topupOrderService.completeEpayOrder(payload, clientIp);
            return true;
        } catch (RuntimeException exception) {
            LOGGER.error("Epay topup callback failed, tradeNo={}, clientIp={}", tradeNo, clientIp, exception);
            return false;
        }
    }

    private TopupPricing calculatePricing(EpaySettings settings, long requestedAmount, String userGroup) {
        return topupPricingService.calculate(
                requestedAmount,
                settings.getMinTopup(),
                settings.getUnitPrice(),
                settings.resolveGroupRatio(userGroup),
                settings.resolveDiscount(requestedAmount)
        );
    }

    private TopupEntity buildPendingOrder(Integer userId,
                                           TopupPricing pricing,
                                           String tradeNo,
                                           String paymentMethod) {
        TopupEntity order = new TopupEntity();
        order.setUserId(userId);
        order.setAmount(pricing.getNormalizedAmount());
        order.setMoney(pricing.getMoney());
        order.setTradeNo(tradeNo);
        order.setPaymentMethod(paymentMethod);
        order.setPaymentProvider(PaymentProviderConstants.EPAY);
        order.setMockSessionId(null);
        order.setStatus(TopupOrderStatus.PENDING.getValue());
        order.setCreateTime(clock.instant().getEpochSecond());
        order.setCompleteTime(0L);
        return order;
    }

    private void validateUser(Integer userId) {
        if (userId == null || userId <= 0) {
            throw new I18nBusinessException(ErrorCode.UNAUTHORIZED, I18nMessageKeys.AUTH_NOT_LOGGED_IN);
        }
    }

    private String safe(Map<String, String> parameters, String key) {
        if (parameters == null) {
            return "";
        }
        String value = parameters.get(key);
        return value == null ? "" : value;
    }
}
