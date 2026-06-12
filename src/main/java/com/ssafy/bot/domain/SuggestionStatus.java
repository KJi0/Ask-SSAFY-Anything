package com.ssafy.bot.domain;

/**
 * 건의사항 처리 상태(관리자용).
 * OPEN     - 접수
 * REVIEWED - 검토함
 * DONE     - 반영함
 */
public enum SuggestionStatus {
    OPEN,
    REVIEWED,
    DONE
}
