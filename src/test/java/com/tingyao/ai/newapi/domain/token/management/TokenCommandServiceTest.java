package com.tingyao.ai.newapi.domain.token.management;

import com.tingyao.ai.newapi.domain.token.key.GeneratedToken;
import com.tingyao.ai.newapi.domain.token.key.TokenHashService;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyCodec;
import com.tingyao.ai.newapi.domain.token.key.TokenKeyGenerator;
import com.tingyao.ai.newapi.infrastructure.persistence.token.entity.TokenEntity;
import com.tingyao.ai.newapi.infrastructure.persistence.token.repository.TokenRepository;
import com.tingyao.ai.newapi.web.dto.token.TokenCreateRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TokenCommandServiceTest {

    @Test
    void persistsBareGeneratedKeyWithoutSkPrefix() {
        TokenRepository tokenRepository = mock(TokenRepository.class);
        TokenKeyGenerator tokenKeyGenerator = mock(TokenKeyGenerator.class);
        TokenHashService tokenHashService = mock(TokenHashService.class);
        TokenKeyCodec tokenKeyCodec = mock(TokenKeyCodec.class);
        TokenCommandService tokenCommandService = new TokenCommandService(
                tokenRepository, tokenKeyGenerator, tokenHashService, tokenKeyCodec);
        GeneratedToken generatedToken = new GeneratedToken("abc123", "abc123");
        TokenCreateRequest request = new TokenCreateRequest();
        request.setName("raw-key");

        when(tokenRepository.isPersistenceAvailable()).thenReturn(true);
        when(tokenKeyGenerator.generate()).thenReturn(generatedToken);
        when(tokenHashService.hashNormalizedKey("abc123")).thenReturn("key-hash");
        when(tokenRepository.findByHash("key-hash")).thenReturn(Optional.empty());
        when(tokenKeyCodec.encode("abc123")).thenReturn("ciphertext");

        tokenCommandService.createToken(1, request);

        ArgumentCaptor<TokenEntity> tokenCaptor = ArgumentCaptor.forClass(TokenEntity.class);
        verify(tokenRepository).insert(tokenCaptor.capture());
        TokenEntity tokenEntity = tokenCaptor.getValue();
        assertThat(tokenEntity.getKeyPrefix()).isEqualTo("abc123");
        assertThat(tokenEntity.getKeyHash()).isEqualTo("key-hash");
        assertThat(tokenEntity.getKeyCiphertext()).isEqualTo("ciphertext");
        verify(tokenKeyCodec).encode("abc123");
    }
}
