package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import java.net.InetAddress;
import org.springframework.stereotype.Component;

/** 使用 JVM DNS 解析器查询主机地址。 */
@Component
public class DefaultHostAddressResolver implements HostAddressResolver {

    @Override
    public InetAddress[] resolve(String host) throws Exception {
        return InetAddress.getAllByName(host);
    }
}
