package com.tingyao.ai.newapi.web.dto.billing;

public class NavigationAccessResponse {
    /** 请求是否成功。 */
    private final boolean success;
    /** 用户可见响应消息。 */
    private final String message;

    public NavigationAccessResponse(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public boolean isSuccess() { return success; }
    public String getMessage() { return message; }
}
