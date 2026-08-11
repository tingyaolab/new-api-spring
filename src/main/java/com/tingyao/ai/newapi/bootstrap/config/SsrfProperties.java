package com.tingyao.ai.newapi.bootstrap.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 出站 URL 访问的 SSRF 防护配置，对齐 Go FetchSetting 默认值。 */
@ConfigurationProperties(prefix = "newapi.ssrf")
public class SsrfProperties {

    /** 默认开启，关闭仅限受控的兼容场景。 */
    private boolean enabled = true;

    /** 是否允许私有、保留或本地 IP。 */
    private boolean allowPrivateIp;

    /** true 为域名白名单，false 为域名黑名单。 */
    private boolean domainFilterMode;

    /** true 为 IP 白名单，false 为 IP 黑名单。 */
    private boolean ipFilterMode;

    /** 域名规则，支持精确域名与 *.example.com。 */
    private List<String> domainList = new ArrayList<>();

    /** IP 或 CIDR 规则。 */
    private List<String> ipList = new ArrayList<>();

    /** 允许端口或端口范围，例如 443、8000-9000。 */
    private List<String> allowedPorts = new ArrayList<>(List.of("80", "443", "8080", "8443"));

    /** 是否对域名解析出的 IP 应用 IP 规则。 */
    private boolean applyIpFilterForDomain = true;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isAllowPrivateIp() { return allowPrivateIp; }
    public void setAllowPrivateIp(boolean allowPrivateIp) { this.allowPrivateIp = allowPrivateIp; }
    public boolean isDomainFilterMode() { return domainFilterMode; }
    public void setDomainFilterMode(boolean domainFilterMode) { this.domainFilterMode = domainFilterMode; }
    public boolean isIpFilterMode() { return ipFilterMode; }
    public void setIpFilterMode(boolean ipFilterMode) { this.ipFilterMode = ipFilterMode; }
    public List<String> getDomainList() { return domainList; }
    public void setDomainList(List<String> domainList) { this.domainList = domainList == null ? new ArrayList<>() : new ArrayList<>(domainList); }
    public List<String> getIpList() { return ipList; }
    public void setIpList(List<String> ipList) { this.ipList = ipList == null ? new ArrayList<>() : new ArrayList<>(ipList); }
    public List<String> getAllowedPorts() { return allowedPorts; }
    public void setAllowedPorts(List<String> allowedPorts) { this.allowedPorts = allowedPorts == null ? new ArrayList<>() : new ArrayList<>(allowedPorts); }
    public boolean isApplyIpFilterForDomain() { return applyIpFilterForDomain; }
    public void setApplyIpFilterForDomain(boolean applyIpFilterForDomain) { this.applyIpFilterForDomain = applyIpFilterForDomain; }
}
