package com.tingyao.ai.newapi.domain.content;

import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.domain.option.constant.LegalOptionKeys;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FrontendContentServiceTest {

    private OptionService optionService;
    private FrontendContentService service;

    @BeforeEach
    void setUp() {
        optionService = mock(OptionService.class);
        service = new FrontendContentService(optionService);
    }

    @Test
    void readsGoOptionKeysAndPreservesRawContent() {
        when(optionService.getValue("HomePageContent")).thenReturn(Optional.of("  home  "));
        when(optionService.getValue("Notice")).thenReturn(Optional.of("  notice  "));
        when(optionService.getValue("About")).thenReturn(Optional.of("  about  "));
        when(optionService.getValue(LegalOptionKeys.USER_AGREEMENT)).thenReturn(Optional.of("  agreement  "));
        when(optionService.getValue(LegalOptionKeys.PRIVACY_POLICY)).thenReturn(Optional.of("  privacy  "));

        assertThat(service.getHomePageContent()).isEqualTo("  home  ");
        assertThat(service.getNotice()).isEqualTo("  notice  ");
        assertThat(service.getAbout()).isEqualTo("  about  ");
        assertThat(service.getUserAgreement()).isEqualTo("  agreement  ");
        assertThat(service.getPrivacyPolicy()).isEqualTo("  privacy  ");
    }

    @Test
    void returnsEmptyStringWhenContentOptionIsMissing() {
        assertThat(service.getHomePageContent()).isEmpty();
        assertThat(service.getNotice()).isEmpty();
        assertThat(service.getAbout()).isEmpty();
        assertThat(service.getUserAgreement()).isEmpty();
        assertThat(service.getPrivacyPolicy()).isEmpty();
    }
}
