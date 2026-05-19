package com.ssafy.bot.domain;

import java.time.Instant;

public class User extends BaseEntity {

    private final String userId;
    private final String email;
    private final String password;
    private final String nickname;
    private final AuthProvider authProvider;

    public User(
            String userId,
            String email,
            String password,
            String nickname,
            AuthProvider authProvider,
            Instant createdAt,
            Instant deletedAt
    ) {
        super(createdAt, deletedAt);
        this.userId = userId;
        this.email = email;
        this.password = password;
        this.nickname = nickname;
        this.authProvider = authProvider;
    }

    public String userId() {
        return userId;
    }

    public String email() {
        return email;
    }

    public String password() {
        return password;
    }

    public String nickname() {
        return nickname;
    }

    public AuthProvider authProvider() {
        return authProvider;
    }
}
