package com.ssafy.bot.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatMessage {

    private Long messageId;
    private Long sessionId;
    private String userId;
    private MessageRole role;
    private String content;
    private String modelName;
    private Float similarityScore;
    private Instant createdAt;
}
