package com.ssafy.bot.dto;

import com.ssafy.bot.domain.User;

import java.time.Instant;

public record AuthResponse(
        String userId,
        String email,
        String nickname,
        String authProvider,
        Instant createdAt,
        String tokenType,
        String accessToken,
        String refreshToken,
        long accessTokenExpiresIn,
        long refreshTokenExpiresIn
) {
    public static AuthResponse from(
            User user,
            String accessToken,
            String refreshToken,
            long accessTokenExpiresIn,
            long refreshTokenExpiresIn
    ) {
        return new AuthResponse(
                user.getUserId(),
                user.getEmail(),
                user.getNickname(),
                user.getAuthProvider().name(),
                user.getCreatedAt(),
                "Bearer",
                accessToken,
                refreshToken,
                accessTokenExpiresIn,
                refreshTokenExpiresIn
        );
    }
}
