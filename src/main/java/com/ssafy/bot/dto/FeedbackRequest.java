package com.ssafy.bot.dto;

/**
 * 피드백 제출 요청.
 * rating  - "LIKE" | "DISLIKE" (필수)
 * reason  - "NOT_FOUND" | "WRONG_ANSWER" | "UNCLEAR_SOURCE" | "LOW_TRUST" (DISLIKE 일 때만 사용, 선택)
 * comment - 자유 의견 (항상 선택)
 */
public record FeedbackRequest(
        Long messageId,
        String rating,
        String reason,
        String comment
) {
}
