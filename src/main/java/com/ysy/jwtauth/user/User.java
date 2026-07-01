package com.ysy.jwtauth.user;

/**
 * 저장되는 사용자. 비밀번호는 암호화한 값만 가진다.
 */
public record User(String username, String passwordHash, Role role) {
}
