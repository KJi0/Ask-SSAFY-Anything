package com.ssafy.bot.dto;

import com.ssafy.bot.domain.ChatSession;

import java.time.Instant;

public record ChatSessionResponse(
        Long sessionId,
        Instant createdAt,
        Instant updatedAt
) {
    public static ChatSessionResponse from(ChatSession session) {
        return new ChatSessionResponse(
                session.getSessionId(),
                session.getCreatedAt(),
                session.getUpdatedAt()
        );
    }
}
