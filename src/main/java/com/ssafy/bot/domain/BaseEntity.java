package com.ssafy.bot.domain;

import java.time.Instant;

public abstract class BaseEntity {

    private final Instant createdAt;
    private Instant deletedAt;

    protected BaseEntity(Instant createdAt, Instant deletedAt) {
        this.createdAt = createdAt;
        this.deletedAt = deletedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant deletedAt() {
        return deletedAt;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void softDelete() {
        this.deletedAt = Instant.now();
    }
}
