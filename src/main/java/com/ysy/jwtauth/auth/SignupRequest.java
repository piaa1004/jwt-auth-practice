package com.ysy.jwtauth.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 회원가입 요청. 권한(role)은 받지 않는다: 가입하면 누구나 USER 이다.
 */
public record SignupRequest(
        @NotBlank(message = "아이디를 입력하세요.")
        @Size(min = 4, max = 20, message = "아이디는 4~20자로 입력하세요.")
        @Pattern(regexp = "^[A-Za-z0-9_]*$", message = "아이디는 영문, 숫자, _ 만 쓸 수 있습니다.")
        String username,

        // BCrypt 는 72바이트까지만 쓰므로, 길이와 문자를 제한한다(공백 없는 영문 · 숫자 · 특수문자).
        @NotBlank(message = "비밀번호를 입력하세요.")
        @Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력하세요.")
        @Pattern(regexp = "^[\\x21-\\x7E]*$", message = "비밀번호는 공백 없는 영문, 숫자, 특수문자만 쓸 수 있습니다.")
        String password) {
}
