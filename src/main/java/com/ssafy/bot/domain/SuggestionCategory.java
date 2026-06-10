package com.ssafy.bot.domain;

/**
 * 건의사항 유형.
 * FEATURE - 기능 제안
 * BUG     - 오류 신고
 * CONTENT - 내용/답변 품질
 * ETC     - 기타
 */
public enum SuggestionCategory {
    FEATURE,
    BUG,
    CONTENT,
    ETC
}
