package com.warkop.api.controller;

import com.warkop.api.dto.LoginRequest;
import com.warkop.api.dto.LoginResponse;
import com.warkop.api.dto.RefreshRequest;
import com.warkop.api.dto.TokenRefreshResponse;
import com.warkop.api.exception.KredensialTidakValidException;
import com.warkop.api.service.AuthService;
import com.warkop.api.security.ApiPrincipal;
import com.warkop.api.security.AuthRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AuthRateLimiter authRateLimiter;

    public AuthController(AuthService authService, AuthRateLimiter authRateLimiter) {
        this.authService = authService;
        this.authRateLimiter = authRateLimiter;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @RequestBody(required = false) LoginRequest request, HttpServletRequest httpRequest) {
        authRateLimiter.checkLogin(httpRequest.getRemoteAddr(), request == null ? null : request.getUsername());
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenRefreshResponse> refresh(
            @RequestBody(required = false) RefreshRequest request, HttpServletRequest httpRequest) {
        authRateLimiter.checkRefresh(httpRequest.getRemoteAddr(), request == null ? null : request.getRefreshToken());
        var result = authService.refresh(request == null ? null : request.getRefreshToken());
        // The service transaction has committed before this 401 is constructed.
        return result.map(ResponseEntity::ok)
                .orElseThrow(KredensialTidakValidException::new);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @AuthenticationPrincipal ApiPrincipal principal) {
        authService.logoutBySession(principal.sid());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).build();
    }
}
