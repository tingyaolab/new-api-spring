package com.tingyao.ai.newapi.web.dto.user;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TwoFactorStatsView(
        @JsonProperty("total_users") long totalUsers,
        @JsonProperty("enabled_users") long enabledUsers,
        @JsonProperty("enabled_rate") String enabledRate) {
}
