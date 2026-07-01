package com.ysy.jwtauth.security;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.ysy.jwtauth.user.UserStore;

/**
 * 저장소의 사용자를 Spring Security 의 UserDetails 로 바꿔 준다. 저장된 권한을 그대로 쓴다.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserStore userStore;

    public CustomUserDetailsService(UserStore userStore) {
        this.userStore = userStore;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        com.ysy.jwtauth.user.User user = userStore.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("사용자를 찾을 수 없습니다."));

        return User.withUsername(user.username())
                .password(user.passwordHash())
                .roles(user.role().name()) // ROLE_USER 또는 ROLE_ADMIN
                .build();
    }
}
