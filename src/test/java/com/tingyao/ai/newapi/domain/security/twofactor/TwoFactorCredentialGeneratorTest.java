package com.tingyao.ai.newapi.domain.security.twofactor;

import com.tingyao.ai.newapi.domain.option.OptionService;
import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TwoFactorCredentialGeneratorTest {

    @Test
    void generatesGoCompatibleSecretBackupCodesAndQrData() {
        OptionService optionService = mock(OptionService.class);
        when(optionService.getValue("SystemName")).thenReturn(Optional.of("New API"));
        TwoFactorCredentialGenerator generator = new TwoFactorCredentialGenerator(
                new SecureRandom(new byte[]{1, 2, 3, 4}),
                optionService
        );

        String secret = generator.generateSecret();
        List<String> backupCodes = generator.generateBackupCodes();
        String qrCodeData = generator.buildQrCodeData(secret, "alice");

        assertThat(secret).matches("[A-Z2-7]{32}");
        assertThat(backupCodes).hasSize(4).allMatch(code -> code.matches("[A-Z0-9]{4}-[A-Z0-9]{4}"));
        assertThat(qrCodeData).isEqualTo("otpauth://totp/New API:alice (New API)?secret=" + secret
                + "&issuer=New API&digits=6&period=30");
    }
}
