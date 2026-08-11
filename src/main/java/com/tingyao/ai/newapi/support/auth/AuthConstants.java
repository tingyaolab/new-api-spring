package com.tingyao.ai.newapi.support.auth;

public final class AuthConstants {

    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String HEADER_NEW_API_USER = "New-Api-User";
    public static final String HEADER_AUTH_VERSION = "Auth-Version";
    public static final String AUTH_VERSION = "864b7076dbcd0a3c01b5520316720ebf";

    public static final String SESSION_USER_ID = "id";
    public static final String SESSION_USERNAME = "username";
    public static final String SESSION_ROLE = "role";
    public static final String SESSION_STATUS = "status";
    public static final String SESSION_GROUP = "group";
    public static final String SESSION_PENDING_USER_ID = "pending_user_id";
    public static final String SESSION_PENDING_USERNAME = "pending_username";
    public static final String SESSION_OAUTH_STATE = "oauth_state";
    public static final String SESSION_AFFILIATE_CODE = "aff";

    public static final int ROLE_COMMON_USER = 1;
    public static final int ROLE_ADMIN_USER = 10;
    public static final int ROLE_ROOT_USER = 100;

    public static final int USER_STATUS_ENABLED = 1;
    public static final int USER_STATUS_DISABLED = 2;

    private AuthConstants() {
    }
}
