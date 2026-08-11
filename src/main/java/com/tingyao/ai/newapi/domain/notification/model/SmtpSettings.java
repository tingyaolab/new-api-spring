package com.tingyao.ai.newapi.domain.notification.model;

/** 从系统 Option 解析出的 SMTP 运行时配置。 */
public class SmtpSettings {

    /** SMTP 主机和端口。 */
    private final String server;
    private final int port;

    /** 认证账号与发送地址。 */
    private final String account;
    private final String from;
    private final String token;

    /** 传输安全与认证机制开关。 */
    private final boolean sslEnabled;
    private final boolean startTlsEnabled;
    private final boolean insecureSkipVerify;
    private final boolean forceAuthLogin;

    /** 邮件发件人显示名称。 */
    private final String systemName;

    public SmtpSettings(String server,
                        int port,
                        String account,
                        String from,
                        String token,
                        boolean sslEnabled,
                        boolean startTlsEnabled,
                        boolean insecureSkipVerify,
                        boolean forceAuthLogin,
                        String systemName) {
        this.server = server;
        this.port = port;
        this.account = account;
        this.from = from;
        this.token = token;
        this.sslEnabled = sslEnabled;
        this.startTlsEnabled = startTlsEnabled;
        this.insecureSkipVerify = insecureSkipVerify;
        this.forceAuthLogin = forceAuthLogin;
        this.systemName = systemName;
    }

    public String getServer() {
        return server;
    }

    public int getPort() {
        return port;
    }

    public String getAccount() {
        return account;
    }

    public String getFrom() {
        return from;
    }

    public String getToken() {
        return token;
    }

    public boolean isSslEnabled() {
        return sslEnabled;
    }

    public boolean isStartTlsEnabled() {
        return startTlsEnabled;
    }

    public boolean isInsecureSkipVerify() {
        return insecureSkipVerify;
    }

    public boolean isForceAuthLogin() {
        return forceAuthLogin;
    }

    public String getSystemName() {
        return systemName;
    }

    public boolean hasAuthentication() {
        return !account.isBlank() && !token.isBlank();
    }
}
