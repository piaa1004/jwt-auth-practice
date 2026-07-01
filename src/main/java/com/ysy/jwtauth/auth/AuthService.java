package com.ysy.jwtauth.auth;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.ysy.jwtauth.security.JwtTokenProvider;
import com.ysy.jwtauth.user.Role;
import com.ysy.jwtauth.user.User;
import com.ysy.jwtauth.user.UserStore;

@Service
public class AuthService {

    private final UserStore userStore;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    /**
     * 없는 아이디로 로그인할 때 비교할 가짜 해시.
     * 없는 아이디도 비밀번호 비교를 한 번 하게 만들어, 응답 시간으로 아이디가 있는지 알 수 없게 한다.
     */
    private final String dummyPasswordHash;

    public AuthService(UserStore userStore, PasswordEncoder passwordEncoder, JwtTokenProvider jwtTokenProvider) {
        this.userStore = userStore;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.dummyPasswordHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    /**
     * 새 사용자를 USER 권한으로 저장한다.
     *
     * @throws DuplicateUsernameException 같은 아이디가 이미 있을 때
     */
    public void signup(String username, String password) {
        User user = new User(username, passwordEncoder.encode(password), Role.USER);
        if (!userStore.saveIfAbsent(user)) {
            throw new DuplicateUsernameException();
        }
    }

    /**
     * 아이디와 비밀번호를 확인하고 JWT 를 발급한다.
     *
     * @throws InvalidCredentialsException 아이디가 없거나 비밀번호가 틀릴 때
     */
    public String login(String username, String password) {
        Optional<User> user = userStore.findByUsername(username);

        // 아이디가 없어도 비교는 한다. 있을 때와 걸리는 시간을 같게 하려는 것이다.
        String hash = user.map(User::passwordHash).orElse(dummyPasswordHash);
        boolean passwordMatches = passwordEncoder.matches(password, hash);

        if (user.isEmpty() || !passwordMatches) {
            throw new InvalidCredentialsException();
        }
        return jwtTokenProvider.createToken(user.get().username());
    }
}
