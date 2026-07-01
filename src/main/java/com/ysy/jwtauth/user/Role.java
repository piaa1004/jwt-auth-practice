package com.ysy.jwtauth.user;

/**
 * 사용자 권한. Spring Security 에는 "ROLE_" 을 붙인 이름(ROLE_USER, ROLE_ADMIN)으로 넘어간다.
 */
public enum Role {
    USER,
    ADMIN
}
