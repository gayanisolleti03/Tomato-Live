package com.tomato.tomato_live.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

/** No database needed: checks that tokens carry the user id and role and cannot be forged. */
class TokenServiceTest {

    private final JwtConfig config = new JwtConfig();
    private final SecretKey key = config.jwtKey("a-test-secret-that-is-at-least-32-chars");

    private User riderWithId(UUID id) {
        User user = new User(Role.RIDER, "Test Rider");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    @Test
    void tokenCarriesUserIdAndRole() {
        UUID id = UUID.randomUUID();
        String token = new TokenService(config.jwtEncoder(key)).issue(riderWithId(id));

        Jwt jwt = config.jwtDecoder(key).decode(token);

        assertThat(jwt.getSubject()).isEqualTo(id.toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("RIDER");
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        SecretKey other = config.jwtKey("a-completely-different-secret-of-32-chars");
        String forged = new TokenService(config.jwtEncoder(other)).issue(riderWithId(UUID.randomUUID()));

        assertThatThrownBy(() -> config.jwtDecoder(key).decode(forged)).isInstanceOf(JwtException.class);
    }

    @Test
    void shortSecretIsRefusedAtStartup() {
        assertThatThrownBy(() -> config.jwtKey("too-short")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void blankSecretGetsARandomKey() {
        assertThat(config.jwtKey("").getEncoded()).hasSize(32);
    }
}
