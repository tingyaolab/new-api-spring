package com.tingyao.ai.newapi.domain.console.validation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tingyao.ai.newapi.domain.option.constant.ConsoleOptionKeys;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConsoleSettingsContentValidatorTest {

    private final ConsoleSettingsContentValidator validator = new ConsoleSettingsContentValidator(new ObjectMapper());

    @Test
    void acceptsEmptyAndNullConsoleJsonLikeGo() {
        assertThat(validator.isValid(ConsoleOptionKeys.API_INFO, "")).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.ANNOUNCEMENTS, "null")).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.FAQ, "   ")).isFalse();
    }

    @Test
    void validatesApiInfoRequiredFieldsColorAndDangerousContent() {
        String valid = "[{\"url\":\"https://api.example.com/v1\",\"route\":\"primary\","
                + "\"description\":\"service endpoint\",\"color\":\"light-green\"}]";
        String dangerous = "[{\"url\":\"https://api.example.com/v1\",\"route\":\"onclick=x\","
                + "\"description\":\"service endpoint\",\"color\":\"blue\"}]";

        assertThat(validator.isValid(ConsoleOptionKeys.API_INFO, valid)).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.API_INFO, dangerous)).isFalse();
        assertThat(validator.isValid(ConsoleOptionKeys.API_INFO, "[{\"url\":\"https://api.example.com\"}]")).isFalse();
    }

    @Test
    void validatesAnnouncementRfc3339TypeAndUtf8ByteLength() {
        String valid = "[{\"content\":\"notice\",\"publishDate\":\"2026-08-01T10:00:00+08:00\","
                + "\"type\":\"warning\",\"extra\":123}]";
        String invalidType = "[{\"content\":\"notice\",\"publishDate\":\"2026-08-01T10:00:00Z\","
                + "\"type\":\"unexpected\"}]";
        String invalidDate = "[{\"content\":\"notice\",\"publishDate\":\"2026-08-01\"}]";

        assertThat(validator.isValid(ConsoleOptionKeys.ANNOUNCEMENTS, valid)).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.ANNOUNCEMENTS, invalidType)).isFalse();
        assertThat(validator.isValid(ConsoleOptionKeys.ANNOUNCEMENTS, invalidDate)).isFalse();
    }

    @Test
    void validatesFaqRequiredFieldsAndUtf8ByteLength() {
        String valid = "[{\"question\":\"How?\",\"answer\":\"Like this.\"}]";
        String missingAnswer = "[{\"question\":\"How?\"}]";
        String tooLongQuestion = "[{\"question\":\"" + "中".repeat(67) + "\",\"answer\":\"answer\"}]";

        assertThat(validator.isValid(ConsoleOptionKeys.FAQ, valid)).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.FAQ, missingAnswer)).isFalse();
        assertThat(validator.isValid(ConsoleOptionKeys.FAQ, tooLongQuestion)).isFalse();
    }

    @Test
    void validatesUptimeKumaUniquenessSlugAndOptionalDescription() {
        String valid = "[{\"categoryName\":\"API\",\"url\":\"https://status.example.com\",\"slug\":\"api-v1\"}]";
        String duplicated = "[{\"categoryName\":\"API\",\"url\":\"https://status.example.com\",\"slug\":\"one\"},"
                + "{\"categoryName\":\"API\",\"url\":\"https://status.example.com\",\"slug\":\"two\"}]";
        String invalidSlug = "[{\"categoryName\":\"API\",\"url\":\"https://status.example.com\",\"slug\":\"api/v1\"}]";

        assertThat(validator.isValid(ConsoleOptionKeys.UPTIME_KUMA_GROUPS, valid)).isTrue();
        assertThat(validator.isValid(ConsoleOptionKeys.UPTIME_KUMA_GROUPS, duplicated)).isFalse();
        assertThat(validator.isValid(ConsoleOptionKeys.UPTIME_KUMA_GROUPS, invalidSlug)).isFalse();
    }
}
