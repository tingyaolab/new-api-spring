package com.tingyao.ai.newapi.domain.security.passkey;

import com.tingyao.ai.newapi.common.error.BusinessException;
import com.tingyao.ai.newapi.common.error.ErrorCode;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.PasskeyOptionKeys;
import com.tingyao.ai.newapi.domain.security.passkey.model.PasskeySettings;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;

/** 复刻 Go BuildWebAuthn 的动态配置、Origin 与 RP ID 推导规则。 */
@Service
public class PasskeySettingsResolver {

    private final OptionService optionService;

    public PasskeySettingsResolver(OptionService optionService) {
        this.optionService = optionService;
    }

    public boolean isEnabled() {
        String value = readOption(PasskeyOptionKeys.ENABLED, "false");
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    public PasskeySettings resolve(HttpServletRequest request) {
        boolean allowInsecureOrigin = isTrue(readOption(PasskeyOptionKeys.ALLOW_INSECURE_ORIGIN, "false"));
        List<String> origins = resolveOrigins(request, allowInsecureOrigin);
        String relyingPartyId = resolveRelyingPartyId(origins);
        String displayName = readOption(PasskeyOptionKeys.RP_DISPLAY_NAME, "");
        if (displayName.isBlank()) {
            displayName = readOption("SystemName", "New API");
        }
        String userVerification = readOption(PasskeyOptionKeys.USER_VERIFICATION,
                PasskeyOptionKeys.DEFAULT_USER_VERIFICATION);
        if (userVerification.isBlank()) {
            userVerification = PasskeyOptionKeys.DEFAULT_USER_VERIFICATION;
        }
        return new PasskeySettings(
                displayName,
                relyingPartyId,
                origins,
                userVerification,
                readOption(PasskeyOptionKeys.ATTACHMENT_PREFERENCE, "")
        );
    }

    private List<String> resolveOrigins(HttpServletRequest request, boolean allowInsecureOrigin) {
        String configuredOrigins = readOption(PasskeyOptionKeys.ORIGINS, "");
        if (!configuredOrigins.isBlank() && !"[]".equals(configuredOrigins)) {
            List<String> origins = new ArrayList<>();
            for (String origin : configuredOrigins.split(",")) {
                String normalizedOrigin = origin.trim();
                if (normalizedOrigin.isEmpty()) {
                    continue;
                }
                ensureSecureOrigin(normalizedOrigin, allowInsecureOrigin);
                origins.add(normalizedOrigin);
            }
            if (!origins.isEmpty()) {
                return origins;
            }
        }

        String serverAddress = readOption("ServerAddress", "");
        if (!serverAddress.isBlank()) {
            ensureSecureOrigin(serverAddress, allowInsecureOrigin);
            return List.of(serverAddress);
        }

        String scheme = resolveScheme(request);
        String host = request == null ? "" : normalize(request.getHeader("Host"));
        if (host.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "无法确定 Passkey 的 Origin，请在系统设置或 Passkey 设置中指定。当前 Host: '"
                            + host + "', ServerAddress: '" + serverAddress + "'");
        }
        if ("http".equals(scheme) && !allowInsecureOrigin && !isLocalHost(host)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "Passkey 仅支持 HTTPS，当前访问: " + scheme + "://" + host + "，请在 Passkey 设置中允许不安全 Origin 或配置 HTTPS");
        }
        return List.of(scheme + "://" + host);
    }

    private String resolveRelyingPartyId(List<String> origins) {
        String configuredRelyingPartyId = readOption(PasskeyOptionKeys.RP_ID, "");
        if (!configuredRelyingPartyId.isBlank()) {
            return hostWithoutPort(configuredRelyingPartyId);
        }
        String serverAddress = readOption("ServerAddress", "");
        if (!serverAddress.isBlank()) {
            return hostWithoutPort(extractHost(serverAddress));
        }
        if (origins.isEmpty()) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 未配置 Origin，无法推导 RPID");
        }
        try {
            URI origin = new URI(origins.getFirst());
            if (origin.getHost() == null || origin.getHost().isBlank()) {
                throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "无法解析 Passkey Origin: " + origins.getFirst());
            }
            return origin.getHost();
        } catch (URISyntaxException exception) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT,
                    "无法解析 Passkey Origin: " + exception.getMessage());
        }
    }

    private void ensureSecureOrigin(String origin, boolean allowInsecureOrigin) {
        if (!allowInsecureOrigin && origin.regionMatches(true, 0, "http://", 0, 7)) {
            throw new BusinessException(ErrorCode.INVALID_ARGUMENT, "Passkey 不允许使用不安全的 Origin: " + origin);
        }
    }

    private String resolveScheme(HttpServletRequest request) {
        if (request == null) {
            return "http";
        }
        String forwardedProto = firstHeaderValue(request.getHeader("X-Forwarded-Proto"));
        if (!forwardedProto.isEmpty()) {
            return forwardedProto.toLowerCase();
        }
        if (request.isSecure()) {
            return "https";
        }
        String scheme = normalize(request.getScheme());
        if (!scheme.isEmpty()) {
            return scheme.toLowerCase();
        }
        String forwardedProtocol = normalize(request.getHeader("X-Forwarded-Protocol"));
        if (!forwardedProtocol.isEmpty()) {
            return forwardedProtocol.toLowerCase();
        }
        return "http";
    }

    private String hostWithoutPort(String host) {
        String normalizedHost = normalize(host);
        if (normalizedHost.isEmpty()) {
            return "";
        }
        try {
            URI address = new URI("//" + normalizedHost);
            return address.getHost() == null ? normalizedHost : address.getHost();
        } catch (URISyntaxException ignored) {
            return normalizedHost;
        }
    }

    private String extractHost(String address) {
        try {
            URI parsedAddress = new URI(address);
            return parsedAddress.getRawAuthority() == null ? address : parsedAddress.getRawAuthority();
        } catch (URISyntaxException ignored) {
            return address;
        }
    }

    private boolean isLocalHost(String host) {
        String withoutPort = hostWithoutPort(host);
        return "localhost".equalsIgnoreCase(withoutPort) || "127.0.0.1".equals(withoutPort);
    }

    private String firstHeaderValue(String headerValue) {
        String value = normalize(headerValue);
        if (value.isEmpty()) {
            return "";
        }
        int separatorIndex = value.indexOf(',');
        return (separatorIndex < 0 ? value : value.substring(0, separatorIndex)).trim();
    }

    private boolean isTrue(String value) {
        return "true".equalsIgnoreCase(value) || "1".equals(value);
    }

    private String readOption(String key, String defaultValue) {
        return optionService.getValue(key).map(String::trim).orElse(defaultValue);
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
