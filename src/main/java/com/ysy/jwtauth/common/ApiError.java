package com.ysy.jwtauth.common;

import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * 모든 오류 응답의 모양.
 *
 * @param code        오류 종류(예: DUPLICATE_USERNAME)
 * @param message     사용자에게 보여 줄 설명
 * @param fieldErrors 입력 검증 실패일 때만: 항목 이름 → 이유
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(String code, String message, Map<String, String> fieldErrors) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of());
    }
}
