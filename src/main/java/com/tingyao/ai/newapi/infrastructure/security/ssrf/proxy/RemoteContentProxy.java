package com.tingyao.ai.newapi.infrastructure.security.ssrf.proxy;

import java.net.URI;

/** 受控远程内容下载使用的渠道代理配置。 */
public class RemoteContentProxy {

    private final URI uri;
    private final Type type;
    private final String host;
    private final int port;
    private final String username;
    private final String password;

    private RemoteContentProxy(URI uri, Type type, String host, int port, String username, String password) {
        this.uri = uri;
        this.type = type;
        this.host = host;
        this.port = port;
        this.username = username;
        this.password = password;
    }

    public static RemoteContentProxy parse(String rawProxy) {
        try {
            // 与 Go NewProxyHttpClient 保持相同的协议白名单。
            URI uri = new URI(rawProxy == null ? "" : rawProxy.trim());
            Type type = Type.fromScheme(uri.getScheme());
            String host = uri.getHost();
            if (host == null || host.isBlank()) {
                throw new IllegalArgumentException("Proxy host is required");
            }
            int port = resolvePort(uri, type);
            String[] credentials = splitCredentials(uri.getUserInfo());
            return new RemoteContentProxy(uri, type, host, port, credentials[0], credentials[1]);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("Proxy URL is invalid");
        }
    }

    public URI getUri() {
        return uri;
    }

    public Type getType() {
        return type;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public boolean hasCredentials() {
        return username != null && !username.isBlank();
    }

    private static int resolvePort(URI uri, Type type) {
        // HTTP 代理允许省略端口，SOCKS5 与 Go 一样要求显式端口。
        if (uri.getPort() > 0 && uri.getPort() <= 65535) {
            return uri.getPort();
        }
        if (uri.getPort() == -1 && type == Type.HTTP) {
            return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
        }
        throw new IllegalArgumentException("Proxy port is required");
    }

    private static String[] splitCredentials(String userInfo) {
        // 用户名允许省略密码，交由各协议客户端执行认证。
        if (userInfo == null || userInfo.isBlank()) {
            return new String[]{"", ""};
        }
        int separator = userInfo.indexOf(':');
        if (separator < 0) {
            return new String[]{userInfo, ""};
        }
        return new String[]{userInfo.substring(0, separator), userInfo.substring(separator + 1)};
    }

    public enum Type {
        HTTP,
        SOCKS5;

        private static Type fromScheme(String scheme) {
            if ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme)) {
                return HTTP;
            }
            if ("socks5".equalsIgnoreCase(scheme) || "socks5h".equalsIgnoreCase(scheme)) {
                return SOCKS5;
            }
            throw new IllegalArgumentException("Proxy scheme is not supported");
        }
    }
}
