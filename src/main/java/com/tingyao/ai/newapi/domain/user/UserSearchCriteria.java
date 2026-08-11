package com.tingyao.ai.newapi.domain.user;

public class UserSearchCriteria {

    private final String keyword;
    private final String userGroup;
    private final Integer role;
    private final Integer status;
    private final int page;
    private final int pageSize;

    public UserSearchCriteria(String keyword,
                              String userGroup,
                              Integer role,
                              Integer status,
                              int page,
                              int pageSize) {
        this.keyword = keyword;
        this.userGroup = userGroup;
        this.role = role;
        this.status = status;
        this.page = page;
        this.pageSize = pageSize;
    }

    public String getKeyword() {
        return keyword;
    }

    public String getUserGroup() {
        return userGroup;
    }

    public Integer getRole() {
        return role;
    }

    public Integer getStatus() {
        return status;
    }

    public int getPage() {
        return page;
    }

    public int getPageSize() {
        return pageSize;
    }

    public int getOffset() {
        return (page - 1) * pageSize;
    }
}
