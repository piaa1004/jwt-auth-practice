package com.ysy.jwtauth.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.ysy.jwtauth.security.JwtTokenProvider;
import com.ysy.jwtauth.user.Role;
import com.ysy.jwtauth.user.User;
import com.ysy.jwtauth.user.UserStore;

class AuthServiceTest {

    private UserStore userStore;
    private PasswordEncoder passwordEncoder;
    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userStore = new UserStore();
        passwordEncoder = new BCryptPasswordEncoder(4); // 테스트 속도를 위해 낮은 강도
        jwtTokenProvider = new JwtTokenProvider("test-only-secret-key-at-least-32-bytes-long", 60_000);
        authService = new AuthService(userStore, passwordEncoder, jwtTokenProvider);
    }

    @Test
    void 가입하면_USER_권한과_암호화한_비밀번호로_저장한다() {
        authService.signup("alice", "password1!");

        User saved = userStore.findByUsername("alice").orElseThrow();
        assertThat(saved.role()).isEqualTo(Role.USER);
        assertThat(saved.passwordHash()).isNotEqualTo("password1!");
        assertThat(passwordEncoder.matches("password1!", saved.passwordHash())).isTrue();
    }

    @Test
    void 같은_아이디로_다시_가입하면_실패한다() {
        authService.signup("alice", "password1!");

        assertThatThrownBy(() -> authService.signup("alice", "other-password"))
                .isInstanceOf(DuplicateUsernameException.class);
    }

    @Test
    void 비밀번호가_맞으면_그_사용자의_토큰을_준다() {
        authService.signup("alice", "password1!");

        String token = authService.login("alice", "password1!");

        assertThat(jwtTokenProvider.parseUsername(token)).contains("alice");
    }

    @Test
    void 비밀번호가_틀리면_실패한다() {
        authService.signup("alice", "password1!");

        assertThatThrownBy(() -> authService.login("alice", "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void 없는_사용자는_실패한다() {
        assertThatThrownBy(() -> authService.login("nobody", "password1!"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void 없는_사용자도_비밀번호_비교를_한다() {
        // 비교를 건너뛰면 응답이 빨라져, 응답 시간으로 아이디가 있는지 알 수 있다.
        PasswordEncoder spyEncoder = spy(new BCryptPasswordEncoder(4));
        AuthService service = new AuthService(new UserStore(), spyEncoder, jwtTokenProvider);

        assertThatThrownBy(() -> service.login("nobody", "password1!"))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(spyEncoder).matches(eq("password1!"), anyString());
    }
}
