package com.tingyao.ai.newapi.domain.notification.mail;

import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

/** 从与 Go 管理端相同的 Option 键读取 SMTP 配置。 */
@Service
public class SmtpSettingsResolver {

    private static final int DEFAULT_SMTP_PORT = 587;

    private final OptionService optionService;

    public SmtpSettingsResolver(OptionService optionService) {
        this.optionService = optionService;
    }

    /** 每次投递重新解析，允许管理员修改 Option 后立即生效。 */
    public SmtpSettings resolve() {
        String account = readText("SMTPAccount", "");
        String from = readText("SMTPFrom", "");
        // Go 在 SMTPFrom 为空时兼容性回退到 SMTPAccount。
        String effectiveFrom = from.isBlank() ? account : from;
        SmtpSettings settings = new SmtpSettings(
                readText("SMTPServer", ""),
                readPort(),
                account,
                effectiveFrom,
                readText("SMTPToken", ""),
                readBoolean("SMTPSSLEnabled"),
                readBoolean("SMTPStartTLSEnabled"),
                readBoolean("SMTPInsecureSkipVerify"),
                readBoolean("SMTPForceAuthLogin"),
                readText("SystemName", "New API")
        );
        validate(settings);
        return settings;
    }

    private int readPort() {
        String rawPort = readText("SMTPPort", String.valueOf(DEFAULT_SMTP_PORT));
        try {
            int port = Integer.parseInt(rawPort);
            if (port < 1 || port > 65535) {
                throw new NumberFormatException("SMTP port is out of range");
            }
            return port;
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("SMTP port is invalid", exception);
        }
    }

    private boolean readBoolean(String key) {
        return Boolean.parseBoolean(readText(key, "false"));
    }

    private String readText(String key, String defaultValue) {
        return optionService.getValue(key).orElse(defaultValue).trim();
    }

    private void validate(SmtpSettings settings) {
        // 邮件发送前显式失败，避免把未配置状态伪装为投递成功。
        if (settings.getServer().isBlank()) {
            throw new IllegalStateException("SMTP server is not configured");
        }
        if (settings.getFrom().isBlank() || !settings.getFrom().contains("@")) {
            throw new IllegalStateException("SMTP sender address is invalid");
        }
    }
}
