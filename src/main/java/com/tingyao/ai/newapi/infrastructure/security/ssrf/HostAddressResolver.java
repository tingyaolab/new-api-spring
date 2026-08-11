package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.net.InetAddress;

/** 可替换 DNS 解析边界，便于下载前与连接前重复校验。 */
@FunctionalInterface
public interface HostAddressResolver {

    InetAddress[] resolve(String host) throws Exception;
}
