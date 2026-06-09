package com.ssafy.bot.domain;

/**
 * DISLIKE 피드백의 이유 칩.
 * NOT_FOUND      - 원하는 정보 못찾음
 * WRONG_ANSWER   - 틀린 답변 신고
 * UNCLEAR_SOURCE - 출처 불분명
 * LOW_TRUST      - 신뢰도 낮음
 */
public enum FeedbackReason {
    NOT_FOUND,
    WRONG_ANSWER,
    UNCLEAR_SOURCE,
    LOW_TRUST
}
