package com.ssafy.bot.dto;

import com.ssafy.bot.domain.User;

import java.time.Instant;

public record SignupResponse(
        String userId,
        String email,
        String nickname,
        String authProvider,
        Instant createdAt,
        String tokenType,
        String accessToken
) {
    public static SignupResponse from(User user, String accessToken) {
        return new SignupResponse(
                user.getUserId(),
                user.getEmail(),
                user.getNickname(),
                user.getAuthProvider().name(),
                user.getCreatedAt(),
                "Bearer",
                accessToken
        );
    }
}
