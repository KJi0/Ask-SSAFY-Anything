package com.ssafy.bot.controller;

import com.ssafy.bot.dto.AuthResponse;
import com.ssafy.bot.dto.KakaoAuthorizeUrlResponse;
import com.ssafy.bot.dto.KakaoLoginRequest;
import com.ssafy.bot.dto.LoginRequest;
import com.ssafy.bot.dto.LogoutRequest;
import com.ssafy.bot.dto.RefreshTokenRequest;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.exception.UnauthorizedException;
import com.ssafy.bot.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/api/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse signup(@Valid @RequestBody SignupRequest request) {
        return authService.signup(request);
    }

    @PostMapping("/api/auth/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @GetMapping("/api/auth/kakao/authorize-url")
    public KakaoAuthorizeUrlResponse kakaoAuthorizeUrl(@RequestParam(required = false) String state) {
        return new KakaoAuthorizeUrlResponse(authService.createKakaoAuthorizationUrl(state));
    }

    @PostMapping("/api/auth/kakao/login")
    public AuthResponse kakaoLogin(@Valid @RequestBody KakaoLoginRequest request) {
        return authService.loginWithKakao(request.code(), request.redirectUri());
    }

    @GetMapping("/api/auth/kakao/callback")
    public AuthResponse kakaoCallback(
            @RequestParam String code,
            @RequestParam(required = false) String state
    ) {
        return authService.loginWithKakao(code, null);
    }

    @PostMapping("/api/auth/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return authService.refresh(request.refreshToken());
    }

    @PostMapping("/api/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.refreshToken());
    }

    @DeleteMapping("/api/auth/me")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@RequestHeader(value = "Authorization", required = false) String authorization) {
        authService.withdraw(extractBearerToken(authorization));
    }

    private String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            throw new UnauthorizedException();
        }
        return authorization.substring(BEARER_PREFIX.length()).trim();
    }
}
