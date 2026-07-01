package com.ysy.jwtauth.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class JwtTokenProviderTest {

    private static final String SECRET = "test-only-secret-key-at-least-32-bytes-long";

    private final JwtTokenProvider provider = new JwtTokenProvider(SECRET, 60_000);

    @Test
    void 만든_토큰에서_사용자_이름을_꺼낸다() {
        String token = provider.createToken("alice");

        assertThat(provider.parseUsername(token)).contains("alice");
    }

    @Test
    void 만료된_토큰은_거부한다() {
        JwtTokenProvider expiredProvider = new JwtTokenProvider(SECRET, -1_000);
        String token = expiredProvider.createToken("alice");

        assertThat(provider.parseUsername(token)).isEmpty();
    }

    @Test
    void 다른_키로_서명한_토큰은_거부한다() {
        JwtTokenProvider otherProvider = new JwtTokenProvider("another-secret-key-that-is-also-32-bytes!", 60_000);
        String token = otherProvider.createToken("alice");

        assertThat(provider.parseUsername(token)).isEmpty();
    }

    @Test
    void 내용을_바꾼_토큰은_거부한다() {
        String[] parts = provider.createToken("alice").split("\\.");
        String forgedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\"}".getBytes(StandardCharsets.UTF_8));
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThat(provider.parseUsername(forged)).isEmpty();
    }

    @Test
    void 형식이_틀린_토큰은_거부한다() {
        assertThat(provider.parseUsername("not-a-jwt")).isEmpty();
        assertThat(provider.parseUsername("")).isEmpty();
        assertThat(provider.parseUsername(null)).isEmpty();
    }

    @Test
    void 유효_시간을_초로_알려준다() {
        assertThat(provider.getValidityInSeconds()).isEqualTo(60);
    }
}
