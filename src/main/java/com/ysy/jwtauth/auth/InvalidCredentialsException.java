package com.ysy.jwtauth.auth;

/**
 * 아이디가 없거나 비밀번호가 틀림. 어느 쪽인지 알려 주지 않으려고 하나로 묶는다.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("아이디 또는 비밀번호가 틀렸습니다.");
    }
}
