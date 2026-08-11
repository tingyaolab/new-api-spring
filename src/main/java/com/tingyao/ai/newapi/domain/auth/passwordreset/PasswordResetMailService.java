package com.tingyao.ai.newapi.domain.auth.passwordreset;

import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpMailGateway;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpSettingsResolver;
import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.option.OptionService;
import org.springframework.stereotype.Service;

import java.util.List;

/** 构造并投递 Go 兼容的密码重置邮件。 */
@Service
public class PasswordResetMailService {

    private final SmtpSettingsResolver smtpSettingsResolver;
    private final SmtpMailGateway smtpMailGateway;
    private final OptionService optionService;

    public PasswordResetMailService(SmtpSettingsResolver smtpSettingsResolver,
                                    SmtpMailGateway smtpMailGateway,
                                    OptionService optionService) {
        this.smtpSettingsResolver = smtpSettingsResolver;
        this.smtpMailGateway = smtpMailGateway;
        this.optionService = optionService;
    }

    /** 链接不额外编码或裁剪斜杠，保持 Go fmt.Sprintf 行为。 */
    public void send(String normalizedEmail, String token) {
        SmtpSettings smtpSettings = smtpSettingsResolver.resolve();
        String systemName = smtpSettings.getSystemName();
        String serverAddress = optionService.getValue("ServerAddress").orElse("");
        String link = serverAddress + "/user/reset?email=" + normalizedEmail + "&token=" + token;
        String subject = systemName + "密码重置";
        String content = "<p>您好，你正在进行" + systemName + "密码重置。</p>"
                + "<p>点击 <a href='" + link + "'>此处</a> 进行密码重置。</p>"
                + "<p>如果链接无法点击，请尝试点击下面的链接或将其复制到浏览器中打开：<br> " + link + " </p>"
                + "<p>重置链接 " + VerificationCodeStore.VALID_MINUTES
                + " 分钟内有效，如果不是本人操作，请忽略。</p>";
        smtpMailGateway.send(smtpSettings, subject, List.of(normalizedEmail), content);
    }
}
