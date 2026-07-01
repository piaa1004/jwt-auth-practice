package com.ysy.jwtauth.admin;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    /**
     * ADMIN 권한만 들어올 수 있다(SecurityConfig 에서 막음).
     */
    @GetMapping
    public AdminResponse admin(@AuthenticationPrincipal UserDetails principal) {
        return new AdminResponse("관리자 전용 페이지입니다.", principal.getUsername());
    }

    public record AdminResponse(String message, String username) {
    }
}
