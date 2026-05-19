package com.ssafy.bot.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class RefreshTokenRepository {

    private final JdbcTemplate jdbcTemplate;

    public RefreshTokenRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(String userId, String tokenHash, Instant expiresAt) {
        jdbcTemplate.update(
                """
                INSERT INTO refresh_tokens (user_id, token_hash, expires_at, created_at, revoked_at)
                VALUES (?, ?, ?, ?, NULL)
                """,
                userId,
                tokenHash,
                Timestamp.from(expiresAt),
                Timestamp.from(Instant.now())
        );
    }

    public Optional<StoredRefreshToken> findActiveByTokenHash(String tokenHash, Instant now) {
        return jdbcTemplate.query(
                        """
                        SELECT token_id, user_id, token_hash, expires_at, created_at, revoked_at
                        FROM refresh_tokens
                        WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > ?
                        """,
                        this::mapStoredRefreshToken,
                        tokenHash,
                        Timestamp.from(now)
                )
                .stream()
                .findFirst();
    }

    public void revokeByTokenHash(String tokenHash) {
        jdbcTemplate.update(
                """
                UPDATE refresh_tokens
                SET revoked_at = ?
                WHERE token_hash = ? AND revoked_at IS NULL
                """,
                Timestamp.from(Instant.now()),
                tokenHash
        );
    }

    private StoredRefreshToken mapStoredRefreshToken(ResultSet rs, int rowNum) throws java.sql.SQLException {
        Timestamp revokedAt = rs.getTimestamp("revoked_at");
        return new StoredRefreshToken(
                rs.getLong("token_id"),
                rs.getString("user_id"),
                rs.getString("token_hash"),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                revokedAt == null ? null : revokedAt.toInstant()
        );
    }

    public record StoredRefreshToken(
            long tokenId,
            String userId,
            String tokenHash,
            Instant expiresAt,
            Instant createdAt,
            Instant revokedAt
    ) {
    }
}
