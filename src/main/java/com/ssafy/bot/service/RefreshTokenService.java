package com.ssafy.bot.service;

import com.ssafy.bot.exception.InvalidRefreshTokenException;
import com.ssafy.bot.repository.RefreshTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;

@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTE_LENGTH = 64;
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();

    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureRandom secureRandom = new SecureRandom();
    private final long refreshTokenExpirationSeconds;

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            @Value("${app.jwt.refresh-token-expiration-seconds:604800}") long refreshTokenExpirationSeconds
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenExpirationSeconds = refreshTokenExpirationSeconds;
    }

    public String issue(String userId) {
        byte[] randomBytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(randomBytes);

        String refreshToken = BASE64_URL_ENCODER.encodeToString(randomBytes);
        refreshTokenRepository.save(
                userId,
                hash(refreshToken),
                Instant.now().plusSeconds(refreshTokenExpirationSeconds)
        );
        return refreshToken;
    }

    public String verifyAndGetUserId(String refreshToken) {
        return refreshTokenRepository.findActiveByTokenHash(hash(refreshToken), Instant.now())
                .orElseThrow(InvalidRefreshTokenException::new)
                .userId();
    }

    public void revoke(String refreshToken) {
        refreshTokenRepository.revokeByTokenHash(hash(refreshToken));
    }

    public long refreshTokenExpirationSeconds() {
        return refreshTokenExpirationSeconds;
    }

    private String hash(String refreshToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(refreshToken.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder(hashed.length * 2);
            for (byte value : hashed) {
                builder.append(String.format("%02x", value & 0xff));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Could not hash refresh token", e);
        }
    }
}
