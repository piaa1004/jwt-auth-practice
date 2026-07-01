package com.ysy.jwtauth.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 서버가 시작할 때 관리자 계정을 만든다.
 * 비밀번호를 코드에 두지 않기 위해 ADMIN_PASSWORD 환경 변수가 있을 때만 만든다.
 */
@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountInitializer.class);

    private final UserStore userStore;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;

    public AdminAccountInitializer(
            UserStore userStore,
            PasswordEncoder passwordEncoder,
            @Value("${app.admin.username}") String username,
            @Value("${app.admin.password}") String password) {
        this.userStore = userStore;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) {
            log.info("ADMIN_PASSWORD 가 없어 관리자 계정을 만들지 않습니다.");
            return;
        }
        if (userStore.saveIfAbsent(new User(username, passwordEncoder.encode(password), Role.ADMIN))) {
            log.info("관리자 계정 '{}' 을 만들었습니다.", username);
        }
    }
}
