package com.ysy.jwtauth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ysy.jwtauth.security.JwtTokenProvider;

/**
 * 서버 전체를 띄워 회원가입 → 로그인 → 토큰으로 접근하는 흐름과 401 · 403 을 확인한다.
 * 저장소는 테스트끼리 공유되므로 테스트마다 다른 아이디를 쓴다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiTest {

    private static final String PASSWORD = "password1!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void 회원가입은_201() throws Exception {
        signup("signup01", PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value("signup01"));
    }

    @Test
    void 같은_아이디로_가입하면_409() throws Exception {
        signup("dup_user", PASSWORD).andExpect(status().isCreated());

        signup("dup_user", PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_USERNAME"));
    }

    @Test
    void 입력값이_틀리면_400과_항목별_이유() throws Exception {
        signup("", "short")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());
    }

    @Test
    void 본문이_JSON이_아니면_400() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void 로그인하면_토큰을_준다() throws Exception {
        signup("login01", PASSWORD);

        login("login01", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.expiresIn").value(60));
    }

    @Test
    void 비밀번호가_틀리면_401() throws Exception {
        signup("login02", PASSWORD);

        login("login02", "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void 토큰_없이_내_정보를_보면_401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void 틀린_토큰으로_내_정보를_보면_401() throws Exception {
        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰은_맞지만_없는_사용자면_401() throws Exception {
        String token = jwtTokenProvider.createToken("ghost_user");

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 토큰으로_내_정보를_보면_200() throws Exception {
        String token = signupAndLogin("me_user");

        mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("me_user"))
                .andExpect(jsonPath("$.roles[0]").value("ROLE_USER"));
    }

    @Test
    void 일반_사용자가_관리자_페이지에_가면_403() throws Exception {
        String token = signupAndLogin("normal_user");

        mockMvc.perform(get("/api/admin").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void 가입할_때_role을_보내도_관리자가_되지_않는다() throws Exception {
        mockMvc.perform(post("/api/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"sneaky_user","password":"%s","role":"ROLE_ADMIN"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isCreated());
        String token = loginAndGetToken("sneaky_user", PASSWORD);

        mockMvc.perform(get("/api/admin").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isForbidden());
    }

    @Test
    void 관리자는_관리자_페이지에_들어간다() throws Exception {
        // application-test.yaml 의 app.admin 값으로 시작할 때 만들어진 계정
        String token = loginAndGetToken("admin", "admin-test-pw");

        mockMvc.perform(get("/api/admin").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"));
    }

    @Test
    void 정하지_않은_주소도_토큰이_없으면_401() throws Exception {
        mockMvc.perform(get("/api/anything"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인한_사용자가_없는_주소에_가면_404() throws Exception {
        String token = signupAndLogin("notfound_user");

        mockMvc.perform(get("/api/anything").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    // ---- 도움 메서드 ----

    private ResultActions signup(String username, String password)
            throws Exception {
        return mockMvc.perform(post("/api/auth/signup")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(username, password)));
    }

    private ResultActions login(String username, String password)
            throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(credentials(username, password)));
    }

    private String signupAndLogin(String username) throws Exception {
        signup(username, PASSWORD).andExpect(status().isCreated());
        return loginAndGetToken(username, PASSWORD);
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        String body = login(username, password)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        return json.get("accessToken").asText();
    }

    private String credentials(String username, String password) throws Exception {
        return objectMapper.writeValueAsString(new Credentials(username, password));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private record Credentials(String username, String password) {
    }
}
