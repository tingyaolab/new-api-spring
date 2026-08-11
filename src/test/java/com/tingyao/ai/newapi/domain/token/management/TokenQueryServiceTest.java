package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenQueryServiceTest {

    @Test
    void returnsBareKeyForFrontendPrefixing() {
        TokenRepository tokenRepository = mock(TokenRepository.class);
        TokenKeyCodec tokenKeyCodec = mock(TokenKeyCodec.class);
        TokenQueryService tokenQueryService = new TokenQueryService(
                tokenRepository, tokenKeyCodec, mock(TokenMaskingService.class));
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setKeyCiphertext("ciphertext");

        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenRepository.findByIdAndUserId(3, 1)).thenReturn(Optional.of(tokenEntity));
        when(tokenKeyCodec.decode("ciphertext")).thenReturn("abc123");

        assertThat(tokenQueryService.getRawKey(1, 3)).isEqualTo("abc123");
    }

    @Test
    void returnsBareKeysForBatchFrontendPrefixing() {
        TokenRepository tokenRepository = mock(TokenRepository.class);
        TokenKeyCodec tokenKeyCodec = mock(TokenKeyCodec.class);
        TokenQueryService tokenQueryService = new TokenQueryService(
                tokenRepository, tokenKeyCodec, mock(TokenMaskingService.class));
        TokenEntity tokenEntity = new TokenEntity();
        tokenEntity.setId(3);
        tokenEntity.setKeyCiphertext("ciphertext");

        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenRepository.findByIdsAndUserId(List.of(3), 1)).thenReturn(List.of(tokenEntity));
        when(tokenKeyCodec.decode("ciphertext")).thenReturn("abc123");

        Map<Integer, String> rawKeys = tokenQueryService.getRawKeys(1, List.of(3));

        assertThat(rawKeys).containsEntry(3, "abc123");
    }
}
