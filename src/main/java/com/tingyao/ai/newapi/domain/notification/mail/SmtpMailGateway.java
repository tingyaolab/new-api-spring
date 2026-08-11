package com.tingyao.ai.newapi.domain.notification.mail;

import com.tingyao.ai.newapi.domain.notification.model.SmtpSettings;
import java.util.List;

/** 隔离 JavaMail 传输细节的 SMTP 外部依赖边界。 */
public interface SmtpMailGateway {

    /** 发送 HTML 邮件。 */
    void send(SmtpSettings settings, String subject, List<String> recipients, String content);
}
