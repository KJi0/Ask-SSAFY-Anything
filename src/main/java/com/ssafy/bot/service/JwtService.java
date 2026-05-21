package com.ssafy.bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.exception.UnauthorizedException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;

@Service
public class JwtService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final Base64.Encoder BASE64_URL_ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder BASE64_URL_DECODER = Base64.getUrlDecoder();

    private final byte[] secret;
    private final long accessTokenExpirationSeconds;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.access-token-expiration-seconds:3600}") long accessTokenExpirationSeconds
    ) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.accessTokenExpirationSeconds = accessTokenExpirationSeconds;
    }

    public String createAccessToken(User user) {
        Instant now = Instant.now();
        long issuedAt = now.getEpochSecond();
        long expiresAt = now.plusSeconds(accessTokenExpirationSeconds).getEpochSecond();

        String header = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
        String payload = "{"
                + "\"sub\":\"" + escapeJson(user.getUserId()) + "\","
                + "\"email\":\"" + escapeJson(user.getEmail()) + "\","
                + "\"nickname\":\"" + escapeJson(user.getNickname()) + "\","
                + "\"authProvider\":\"" + escapeJson(user.getAuthProvider().name()) + "\","
                + "\"iat\":" + issuedAt + ","
                + "\"exp\":" + expiresAt
                + "}";

        String encodedHeader = encode(header);
        String encodedPayload = encode(payload);
        String signature = sign(encodedHeader + "." + encodedPayload);
        return encodedHeader + "." + encodedPayload + "." + signature;
    }

    /**
     * 액세스 토큰을 검증하고 sub(userId)를 반환한다. 서명/만료 불일치 시 UnauthorizedException.
     */
    public String verifyAndGetUserId(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new UnauthorizedException();
        }
        String[] parts = accessToken.split("\\.");
        if (parts.length != 3) {
            throw new UnauthorizedException("잘못된 토큰 형식입니다.");
        }

        String signingInput = parts[0] + "." + parts[1];
        String expectedSignature = sign(signingInput);
        if (!constantTimeEquals(expectedSignature, parts[2])) {
            throw new UnauthorizedException("토큰 서명이 유효하지 않습니다.");
        }

        try {
            byte[] payloadBytes = BASE64_URL_DECODER.decode(parts[1]);
            JsonNode payload = objectMapper.readTree(payloadBytes);

            long exp = payload.path("exp").asLong(0);
            if (exp > 0 && Instant.now().getEpochSecond() >= exp) {
                throw new UnauthorizedException("토큰이 만료되었습니다.");
            }

            String sub = payload.path("sub").asText(null);
            if (sub == null || sub.isBlank()) {
                throw new UnauthorizedException("토큰에 사용자 정보가 없습니다.");
            }
            return sub;
        } catch (UnauthorizedException e) {
            throw e;
        } catch (Exception e) {
            throw new UnauthorizedException("토큰을 해석할 수 없습니다.");
        }
    }

    public long accessTokenExpirationSeconds() {
        return accessTokenExpirationSeconds;
    }

    private String encode(String value) {
        return BASE64_URL_ENCODER.encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private String sign(String value) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret, HMAC_ALGORITHM));
            return BASE64_URL_ENCODER.encodeToString(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Could not create JWT", e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }
}
