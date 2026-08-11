package com.tingyao.ai.newapi.domain.option;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicReference;

@Component
public class OptionCache {

    private final AtomicReference<OptionSnapshot> currentSnapshot = new AtomicReference<>(OptionSnapshot.empty());

    public OptionSnapshot getCurrentSnapshot() {
        return currentSnapshot.get();
    }

    public void replace(OptionSnapshot optionSnapshot) {
        currentSnapshot.set(optionSnapshot);
    }
}
