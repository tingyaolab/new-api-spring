package com.tingyao.ai.newapi.domain.channel;

public class ChannelSearchCriteria {

    private final String keyword;
    private final String model;
    private final String group;
    private final Integer status;
    private final Integer type;
    private final boolean idSort;
    private final String sortBy;
    private final String sortOrder;

    public ChannelSearchCriteria(String keyword,
                                 String model,
                                 String group,
                                 Integer status,
                                 Integer type,
                                 boolean idSort,
                                 String sortBy,
                                 String sortOrder) {
        this.keyword = keyword;
        this.model = model;
        this.group = group;
        this.status = status;
        this.type = type;
        this.idSort = idSort;
        this.sortBy = sortBy;
        this.sortOrder = sortOrder;
    }

    public String getKeyword() {
        return keyword;
    }

    public boolean isKeywordNumeric() {
        return keyword != null && !keyword.isBlank() && keyword.trim().chars().allMatch(Character::isDigit);
    }

    public String getModel() {
        return model;
    }

    public String getGroup() {
        return group;
    }

    public boolean isGroupFilterEnabled() {
        return group != null
                && !group.isBlank()
                && !"all".equalsIgnoreCase(group)
                && !"null".equalsIgnoreCase(group);
    }

    public Integer getStatus() {
        return status;
    }

    public Integer getType() {
        return type;
    }

    public boolean isIdSort() {
        return idSort;
    }

    public String getSortBy() {
        return sortBy;
    }

    public String getSortOrder() {
        return sortOrder;
    }
}
