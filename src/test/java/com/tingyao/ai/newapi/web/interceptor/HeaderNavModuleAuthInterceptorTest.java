package com.tingyao.ai.newapi.web.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.billing.query.PricingQueryService;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.web.controller.billing.PricingController;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HeaderNavModuleAuthInterceptorTest {

    @Test
    void rejectsDisabledPricingModule() throws Exception {
        Fixture fixture = new Fixture("{\"pricing\":{\"enabled\":false}}");

        boolean allowed = fixture.interceptor.preHandle(
                new MockHttpServletRequest(), fixture.response, fixture.handler);

        assertThat(allowed).isFalse();
        assertThat(fixture.response.getStatus()).isEqualTo(403);
        assertThat(fixture.response.getContentAsString()).contains("Pricing module is disabled");
    }

    @Test
    void allowsAnonymousRequestWhenPricingIsPublic() throws Exception {
        Fixture fixture = new Fixture("{\"pricing\":{\"enabled\":true,\"requireAuth\":false}}");

        boolean allowed = fixture.interceptor.preHandle(
                new MockHttpServletRequest(), fixture.response, fixture.handler);

        assertThat(allowed).isTrue();
    }

    @Test
    void delegatesToStrongAuthenticationWhenPricingRequiresLogin() throws Exception {
        Fixture fixture = new Fixture("{\"pricing\":{\"enabled\":true,\"requireAuth\":true}}");
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThat(fixture.interceptor.preHandle(request, fixture.response, fixture.handler)).isTrue();

        verify(fixture.authService).authenticate(request, fixture.response, 1);
    }

    private static final class Fixture {
        private final AuthService authService = mock(AuthService.class);
        private final MockHttpServletResponse response = new MockHttpServletResponse();
        private final HeaderNavModuleAuthInterceptor interceptor;
        private final HandlerMethod handler;

        private Fixture(String headerNavModules) throws NoSuchMethodException {
            OptionService optionService = mock(OptionService.class);
            when(optionService.getValue("HeaderNavModules")).thenReturn(Optional.of(headerNavModules));
            UserRepository userRepository = mock(UserRepository.class);
            when(userRepository.isPersistenceAvailable()).thenReturn(false);
            I18nService i18nService = mock(I18nService.class);
            when(i18nService.translate("pricing.module_disabled")).thenReturn("Pricing module is disabled");
            interceptor = new HeaderNavModuleAuthInterceptor(
                    optionService, authService, mock(UserSessionService.class), userRepository,
                    i18nService, new ObjectMapper());
            PricingController controller = new PricingController(mock(PricingQueryService.class));
            handler = new HandlerMethod(controller, PricingController.class.getMethod("getPricing"));
        }
    }
}
