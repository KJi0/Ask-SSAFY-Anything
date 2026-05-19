package com.ssafy.bot.repository;

import com.ssafy.bot.domain.AuthProvider;
import com.ssafy.bot.domain.User;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;

@Repository
public class UserRepository {

    private final JdbcTemplate jdbcTemplate;
    private final RowMapper<User> userRowMapper = this::mapUser;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public User save(User user) {
        try {
            jdbcTemplate.update(
                    """
                    INSERT INTO users (user_id, email, password, nickname, auth_provider, created_at, deleted_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    user.userId(),
                    user.email(),
                    user.password(),
                    user.nickname(),
                    user.authProvider().name(),
                    Timestamp.from(user.createdAt()),
                    toTimestamp(user.deletedAt())
            );
            return user;
        } catch (DuplicateKeyException e) {
            throw e;
        }
    }

    public Optional<User> findActiveByEmail(String email) {
        return jdbcTemplate.query(
                        """
                        SELECT user_id, email, password, nickname, auth_provider, created_at, deleted_at
                        FROM users
                        WHERE email = ? AND deleted_at IS NULL
                        """,
                        userRowMapper,
                        email
                )
                .stream()
                .findFirst();
    }

    public Optional<User> findActiveById(String userId) {
        return jdbcTemplate.query(
                        """
                        SELECT user_id, email, password, nickname, auth_provider, created_at, deleted_at
                        FROM users
                        WHERE user_id = ? AND deleted_at IS NULL
                        """,
                        userRowMapper,
                        userId
                )
                .stream()
                .findFirst();
    }

    private User mapUser(ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new User(
                rs.getString("user_id"),
                rs.getString("email"),
                rs.getString("password"),
                rs.getString("nickname"),
                AuthProvider.valueOf(rs.getString("auth_provider")),
                rs.getTimestamp("created_at").toInstant(),
                toInstant(rs.getTimestamp("deleted_at"))
        );
    }

    private Timestamp toTimestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
