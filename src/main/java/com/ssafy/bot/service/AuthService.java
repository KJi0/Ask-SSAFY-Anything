package com.ssafy.bot.service;

import com.ssafy.bot.dao.UserDao;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.dto.AuthResponse;
import com.ssafy.bot.dto.LoginRequest;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.exception.InvalidRefreshTokenException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserService userService;
    private final UserDao userDao;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final KakaoOAuthService kakaoOAuthService;

    public AuthService(
            UserService userService,
            UserDao userDao,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            KakaoOAuthService kakaoOAuthService
    ) {
        this.userService = userService;
        this.userDao = userDao;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.kakaoOAuthService = kakaoOAuthService;
    }

    @Transactional
    public AuthResponse signup(SignupRequest request) {
        return issueTokens(userService.signup(request));
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        return issueTokens(userService.authenticate(request.email(), request.password()));
    }

    public String createKakaoAuthorizationUrl(String state) {
        return kakaoOAuthService.createAuthorizationUrl(state);
    }

    @Transactional
    public AuthResponse loginWithKakao(String code, String redirectUri) {
        return issueTokens(kakaoOAuthService.login(code, redirectUri));
    }

    @Transactional
    public AuthResponse refresh(String refreshToken) {
        String userId = refreshTokenService.verifyAndGetUserId(refreshToken);
        User user = userDao.findActiveById(userId)
                .orElseThrow(InvalidRefreshTokenException::new);

        refreshTokenService.revoke(refreshToken);
        return issueTokens(user);
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    @Transactional
    public void withdraw(String accessToken) {
        String userId = jwtService.verifyAndGetUserId(accessToken);
        userService.findActiveById(userId);
        userService.withdraw(userId);
        refreshTokenService.revokeAllForUser(userId);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.createAccessToken(user);
        String refreshToken = refreshTokenService.issue(user.getUserId());
        return AuthResponse.from(
                user,
                accessToken,
                refreshToken,
                jwtService.accessTokenExpirationSeconds(),
                refreshTokenService.refreshTokenExpirationSeconds()
        );
    }
}
