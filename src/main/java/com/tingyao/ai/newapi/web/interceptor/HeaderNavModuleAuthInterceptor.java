package com.tingyao.ai.newapi.web.interceptor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.common.context.AuthContext;
import com.tingyao.ai.newapi.common.context.AuthContextHolder;
import com.tingyao.ai.newapi.domain.option.OptionService;
import com.tingyao.ai.newapi.infrastructure.persistence.user.entity.UserEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.user.repository.UserRepository;
import com.tingyao.ai.newapi.support.auth.AuthConstants;
import com.tingyao.ai.newapi.support.auth.AuthService;
import com.tingyao.ai.newapi.support.auth.UserSessionService;
import com.tingyao.ai.newapi.support.i18n.I18nService;
import com.tingyao.ai.newapi.support.i18n.constant.I18nMessageKeys;
import com.tingyao.ai.newapi.web.annotation.HeaderNavModuleAuth;
import com.tingyao.ai.newapi.web.dto.billing.NavigationAccessResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/** 复现 Go 头部导航模块的动态访问控制。 */
@Component
public class HeaderNavModuleAuthInterceptor implements HandlerInterceptor {

    private final OptionService optionService;
    private final AuthService authService;
    private final UserSessionService userSessionService;
    private final UserRepository userRepository;
    private final I18nService i18nService;
    private final ObjectMapper objectMapper;

    public HeaderNavModuleAuthInterceptor(OptionService optionService,
                                          AuthService authService,
                                          UserSessionService userSessionService,
                                          UserRepository userRepository,
                                          I18nService i18nService,
                                          ObjectMapper objectMapper) {
        this.optionService = optionService;
        this.authService = authService;
        this.userSessionService = userSessionService;
        this.userRepository = userRepository;
        this.i18nService = i18nService;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HeaderNavModuleAuth annotation = findAnnotation(handler);
        if (annotation == null) {
            return true;
        }
        ModuleAccess access = resolveAccess(annotation.value());
        if (!access.enabled) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            String message = i18nService.translate(I18nMessageKeys.PRICING_MODULE_DISABLED);
            objectMapper.writeValue(response.getOutputStream(), new NavigationAccessResponse(false, message));
            return false;
        }
        if (access.requireAuth) {
            authService.authenticate(request, response, AuthConstants.ROLE_COMMON_USER);
        } else {
            populateOptionalSessionUser(request);
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception exception) {
        if (findAnnotation(handler) != null) {
            AuthContextHolder.clear();
        }
    }

    private void populateOptionalSessionUser(HttpServletRequest request) {
        if (!userRepository.isPersistenceAvailable()) {
            return;
        }
        Optional<UserEntity> user = userSessionService.readUserId(request).flatMap(userRepository::findById);
        user.filter(item -> Integer.valueOf(AuthConstants.USER_STATUS_ENABLED).equals(item.getStatus()))
                .ifPresent(item -> AuthContextHolder.set(new AuthContext(
                        item.getId(), item.getUsername(), item.getDisplayName(), item.getRole(),
                        item.getStatus(), item.getUserGroup(), false)));
    }

    private ModuleAccess resolveAccess(String module) {
        String raw = optionService.getValue("HeaderNavModules").orElse("");
        if (raw.isBlank()) {
            return new ModuleAccess(true, false);
        }
        try {
            JsonNode moduleNode = objectMapper.readTree(raw).get(module);
            if (moduleNode == null) {
                return new ModuleAccess(true, false);
            }
            if (moduleNode.isValueNode()) {
                return new ModuleAccess(parseBoolean(moduleNode, true), false);
            }
            return new ModuleAccess(
                    parseBoolean(moduleNode.get("enabled"), true),
                    parseBoolean(moduleNode.get("requireAuth"), false));
        } catch (Exception exception) {
            return new ModuleAccess(true, false);
        }
    }

    private boolean parseBoolean(JsonNode node, boolean fallback) {
        if (node == null || node.isNull()) {
            return fallback;
        }
        if (node.isBoolean()) {
            return node.asBoolean();
        }
        String value = node.asText().trim();
        if ("true".equalsIgnoreCase(value) || "1".equals(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value) || "0".equals(value)) {
            return false;
        }
        return fallback;
    }

    private HeaderNavModuleAuth findAnnotation(Object handler) {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return null;
        }
        HeaderNavModuleAuth annotation = AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getMethod(), HeaderNavModuleAuth.class);
        return annotation != null ? annotation : AnnotatedElementUtils.findMergedAnnotation(
                handlerMethod.getBeanType(), HeaderNavModuleAuth.class);
    }

    private static final class ModuleAccess {
        private final boolean enabled;
        private final boolean requireAuth;

        private ModuleAccess(boolean enabled, boolean requireAuth) {
            this.enabled = enabled;
            this.requireAuth = requireAuth;
        }
    }
}
