package com.tingyao.ai.newapi.domain.payment.epay;

import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.common.error.I18nBusinessException;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.ThemeOptionKeys;
import com.tingyao.ai.newapi.domain.payment.epay.config.EpaySettings;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import org.springframework.stereotype.Component;

import java.net.URI;

/** 构造易支付回调和浏览器返回地址。 */
@Component
public class EpayPaymentUrlBuilder {

    private final OptionService optionService;

    public EpayPaymentUrlBuilder(OptionService optionService) {
        this.optionService = optionService;
    }

    public String buildWalletNotifyUrl(EpaySettings settings) {
        return appendAbsolute(settings.getCallbackAddress(), "/api/user/epay/notify");
    }

    public String buildWalletReturnUrl(EpaySettings settings) {
        return appendAbsolute(settings.getServerAddress(), themeAwarePath(settings, "/console/log"));
    }

    public String buildSubscriptionNotifyUrl(EpaySettings settings) {
        return appendAbsolute(settings.getCallbackAddress(), "/api/subscription/epay/notify");
    }

    public String buildSubscriptionReturnUrl(EpaySettings settings) {
        return appendAbsolute(settings.getCallbackAddress(), "/api/subscription/epay/return");
    }

    public String buildSubscriptionConsoleUrl(EpaySettings settings, String paymentStatus) {
        String path = themeAwarePath(settings, "/console/topup?pay=" + paymentStatus);
        if (settings.getServerAddress() == null || settings.getServerAddress().isBlank()) {
            return path;
        }
        return appendAbsolute(settings.getServerAddress(), path);
    }

    /** 即使商户配置损坏，浏览器返回仍可依据系统地址跳转失败页。 */
    public String buildSubscriptionConsoleUrl(String paymentStatus) {
        String theme = normalizeTheme(optionService.getValue(ThemeOptionKeys.FRONTEND).orElse(""));
        String path = themeAwarePath(theme, "/console/topup?pay=" + paymentStatus);
        String serverAddress = optionService.getValue("ServerAddress").orElse("");
        if (serverAddress.isBlank()) {
            return path;
        }
        return appendAbsolute(serverAddress, path);
    }

    private String themeAwarePath(EpaySettings settings, String path) {
        return themeAwarePath(settings.getTheme(), path);
    }

    private String themeAwarePath(String theme, String path) {
        if (!"default".equals(theme)) {
            return path;
        }
        if (path.startsWith("/console/topup")) {
            return path.replaceFirst("/console/topup", "/wallet");
        }
        if (path.startsWith("/console/log")) {
            return path.replaceFirst("/console/log", "/usage-logs");
        }
        return path;
    }

    private String normalizeTheme(String theme) {
        String normalized = theme == null ? "" : theme.trim();
        if (normalized.length() >= 2 && normalized.startsWith("\"") && normalized.endsWith("\"")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        return ThemeOptionKeys.DEFAULT_THEME.equals(normalized)
                ? ThemeOptionKeys.DEFAULT_THEME
                : ThemeOptionKeys.CLASSIC_THEME;
    }

    private String appendAbsolute(String baseAddress, String path) {
        if (baseAddress == null || baseAddress.isBlank()) {
            throw callbackConfigurationError();
        }
        try {
            URI baseUri = URI.create(baseAddress.trim());
            if (baseUri.getHost() == null
                    || !("http".equalsIgnoreCase(baseUri.getScheme())
                    || "https".equalsIgnoreCase(baseUri.getScheme()))
                    || baseUri.getUserInfo() != null
                    || baseUri.getFragment() != null) {
                throw callbackConfigurationError();
            }
            String base = baseUri.toString();
            while (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            return base + path;
        } catch (I18nBusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw callbackConfigurationError();
        }
    }

    private I18nBusinessException callbackConfigurationError() {
        return new I18nBusinessException(ErrorCode.SYSTEM_ERROR, I18nMessageKeys.PAYMENT_CALLBACK_ERROR);
    }
}
