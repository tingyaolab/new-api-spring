package com.tingyao.ai.newapi.domain.auth.oauth.provider;

import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthUserInfo;
import com.tingyao.ai.newapi.domain.auth.oauth.provider.model.OAuthIdentityType;

import java.net.URI;

/** Standard OAuth provider contract used by the shared callback flow. */
public interface OAuthProvider {

    String slug();

    String displayName();

    String usernamePrefix();

    OAuthIdentityType identityType();

    boolean isEnabled();

    OAuthUserInfo authorize(String code, URI redirectUri);
}
