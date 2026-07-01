package com.ysy.jwtauth.user;

import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    /**
     * 로그인한 사용자 자신의 정보. JWT 필터가 인증을 넣어 준 요청만 여기까지 온다.
     */
    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal UserDetails principal) {
        List<String> roles = principal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .toList();
        return new MeResponse(principal.getUsername(), roles);
    }

    public record MeResponse(String username, List<String> roles) {
    }
}
