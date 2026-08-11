package com.tingyao.ai.newapi.domain.relay.query.protocol;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.systemsetting.DefaultModelRatioProvider;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PredefinedModelCatalogTest {

    @Test
    void loadsPredefinedNamesFromExistingDefaultModelConfiguration() {
        PredefinedModelCatalog catalog = new PredefinedModelCatalog(
                new DefaultModelRatioProvider(),
                new ObjectMapper()
        );

        assertThat(catalog.contains("gpt-4o")).isTrue();
        assertThat(catalog.contains("claude-3-opus-20240229")).isTrue();
        assertThat(catalog.ownerOf("gpt-4o")).isEqualTo("openai");
        assertThat(catalog.ownerOf("MiniMax-M2.7")).isEqualTo("minimax");
        assertThat(catalog.contains("not-a-predefined-model")).isFalse();
    }
}
