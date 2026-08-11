package com.tingyao.ai.newapi.domain.token.key;

import org.springframework.stereotype.Component;
@Component
public class TokenKeyCodec {

    public String encode(String fullKey) {
        // Phase 1 keeps the codec boundary in place so later encryption does not
        // require controller or repository signature changes.
        return fullKey;
    }

    public String decode(String storedValue) {
        return storedValue;
    }
}
