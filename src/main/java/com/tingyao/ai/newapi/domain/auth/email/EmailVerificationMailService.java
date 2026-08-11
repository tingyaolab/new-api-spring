package com.tingyao.ai.newapi.domain.auth.email;

import com.tingyao.ai.newapi.domain.notification.mail.SmtpMailGateway;
import com.tingyao.ai.newapi.domain.notification.mail.SmtpSettingsResolver;
import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import com.tingyao.ai.newapi.domain.auth.verification.VerificationCodeStore;
import org.springframework.stereotype.Service;

import java.util.List;

/** 将邮箱验证码内容交给既有 SMTP 网关发送。 */
@Service
public class EmailVerificationMailService {

    private final SmtpSettingsResolver smtpSettingsResolver;
    private final SmtpMailGateway smtpMailGateway;

    public EmailVerificationMailService(SmtpSettingsResolver smtpSettingsResolver,
                                        SmtpMailGateway smtpMailGateway) {
        this.smtpSettingsResolver = smtpSettingsResolver;
        this.smtpMailGateway = smtpMailGateway;
    }

    /** 邮件主题和 HTML 正文与 Go SendEmailVerification 保持一致。 */
    public void send(String normalizedEmail, String code) {
        SmtpSettings smtpSettings = smtpSettingsResolver.resolve();
        String systemName = smtpSettings.getSystemName();
        String subject = systemName + "邮箱验证邮件";
        String content = "<p>您好，你正在进行" + systemName + "邮箱验证。</p>"
                + "<p>您的验证码为: <strong>" + code + "</strong></p>"
                + "<p>验证码 " + VerificationCodeStore.VALID_MINUTES + " 分钟内有效，如果不是本人操作，请忽略。</p>";
        smtpMailGateway.send(smtpSettings, subject, List.of(normalizedEmail), content);
    }
}
