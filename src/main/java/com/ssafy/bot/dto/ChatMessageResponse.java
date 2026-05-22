package com.ssafy.bot.dto;

import com.ssafy.bot.domain.ChatMessage;
import com.ssafy.bot.domain.MessageRole;

import java.time.Instant;

public record ChatMessageResponse(
        Long messageId,
        Long sessionId,
        String role,
        String content,
        Instant createdAt
) {
    public static ChatMessageResponse from(ChatMessage message) {
        return new ChatMessageResponse(
                message.getMessageId(),
                message.getSessionId(),
                toRoleString(message.getRole()),
                message.getContent(),
                message.getCreatedAt()
        );
    }

    private static String toRoleString(MessageRole role) {
        return role == MessageRole.USER ? "user" : "bot";
    }
}
