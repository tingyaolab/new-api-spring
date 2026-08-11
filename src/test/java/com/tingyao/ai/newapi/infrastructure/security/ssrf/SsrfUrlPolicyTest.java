package com.tingyao.ai.newapi.infrastructure.security.ssrf;

import com.tingyao.ai.newapi.bootstrap.config.SsrfProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 验证出站 URL 的协议和端口基础防护。 */
class SsrfUrlPolicyTest {

    private final SsrfProperties properties = new SsrfProperties();
    private final SsrfUrlPolicy policy = new SsrfUrlPolicy(properties, new SsrfAddressPolicy(properties));

    @Test
    void acceptsDefaultConfiguredHttpPorts() {
        assertThat(policy.validate("https://example.com/video.mp4").getPort()).isEqualTo(-1);
        assertThat(policy.validate("http://example.com:8080/video.mp4").getPort()).isEqualTo(8080);
    }

    @Test
    void rejectsUnsupportedSchemeUserInfoAndPort() {
        assertRejected("file:///etc/passwd");
        assertRejected("https://user@example.com/video.mp4");
        assertRejected("https://example.com:9000/video.mp4");
    }

    private void assertRejected(String url) {
        assertThatThrownBy(() -> policy.validate(url)).isInstanceOf(IllegalArgumentException.class);
    }
}
