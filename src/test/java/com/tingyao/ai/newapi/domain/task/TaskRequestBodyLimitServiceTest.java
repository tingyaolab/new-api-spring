package com.tingyao.ai.newapi.domain.task;

import com.tingyao.ai.newapi.domain.option.OptionService;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TaskRequestBodyLimitServiceTest {

    @Test
    void resolveMaxRequestBodyBytesUsesExistingOptionKey() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("2"));
        TaskRequestBodyLimitService service = new TaskRequestBodyLimitService(optionService);

        assertThat(service.resolveMaxRequestBodyBytes()).isEqualTo(2L * 1024 * 1024);
    }

    @Test
    void resolveMaxRequestBodyBytesFallsBackForInvalidOption() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("MaxRequestBodyMB")).thenReturn(Optional.of("bad"));
        TaskRequestBodyLimitService service = new TaskRequestBodyLimitService(optionService);

        assertThat(service.resolveMaxRequestBodyBytes()).isEqualTo(128L * 1024 * 1024);
    }
}
