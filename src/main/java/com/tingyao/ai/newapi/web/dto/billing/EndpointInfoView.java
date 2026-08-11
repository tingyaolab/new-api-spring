package com.tingyao.ai.newapi.web.dto.billing;

public class EndpointInfoView {
    /** 接口路径。 */
    private final String path;
    /** HTTP 请求方法。 */
    private final String method;

    public EndpointInfoView(String path, String method) {
        this.path = path;
        this.method = method;
    }

    public String getPath() { return path; }
    public String getMethod() { return method; }
}
