package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Component
public class OAuthProviderRegistry {

    private final Map<String, OAuthProvider> providers;

    public OAuthProviderRegistry(List<OAuthProvider> providers) {
        Map<String, OAuthProvider> registered = new LinkedHashMap<>();
        for (OAuthProvider provider : providers) {
            registered.put(provider.slug().toLowerCase(Locale.ROOT), provider);
        }
        this.providers = Map.copyOf(registered);
    }

    public Optional<OAuthProvider> find(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(providers.get(slug.toLowerCase(Locale.ROOT)));
    }
}
