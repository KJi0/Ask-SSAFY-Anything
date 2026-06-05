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

    // 메시지 조회 시 LEFT JOIN feedback 으로 채워지는 피드백 상태 (없으면 null).
    private FeedbackRating feedbackRating;
    private FeedbackReason feedbackReason;
}
