package com.tingyao.ai.newapi.domain.task.content;

import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskContentUrlBuilderTest {

    @Test
    void usesConfiguredServerAddressForProxyUrl() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("ServerAddress")).thenReturn(Optional.of("https://api.example.com/"));

        String url = new TaskContentUrlBuilder(optionService).buildVideoContentUrl("task_demo");

        assertThat(url).isEqualTo("https://api.example.com/v1/videos/task_demo/content");
    }

    @Test
    void usesRelativeProxyUrlWhenServerAddressIsBlank() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("ServerAddress")).thenReturn(Optional.of(""));

        String url = new TaskContentUrlBuilder(optionService).buildVideoContentUrl("task_demo");

        assertThat(url).isEqualTo("/v1/videos/task_demo/content");
    }
}
