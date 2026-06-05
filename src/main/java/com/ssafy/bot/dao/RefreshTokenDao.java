package com.ssafy.bot.dao;

import com.ssafy.bot.domain.RefreshToken;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.util.Optional;

@Mapper
public interface RefreshTokenDao {

    int insert(RefreshToken refreshToken);

    Optional<RefreshToken> findActiveByTokenHash(
            @Param("tokenHash") String tokenHash,
            @Param("now") Instant now
    );

    int revokeByTokenHash(
            @Param("tokenHash") String tokenHash,
            @Param("revokedAt") Instant revokedAt
    );

    int revokeByUserId(
            @Param("userId") String userId,
            @Param("revokedAt") Instant revokedAt
    );
}
