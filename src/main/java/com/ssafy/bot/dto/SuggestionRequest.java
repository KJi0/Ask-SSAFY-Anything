package com.ssafy.bot.dto;

/**
 * 건의사항 제출 요청.
 * category - "FEATURE" | "BUG" | "CONTENT" | "ETC" (선택, 기본 ETC)
 * content  - 건의 내용 (필수)
 * contact  - 회신 받을 이메일 (선택)
 */
public record SuggestionRequest(
        String category,
        String content,
        String contact
) {
}
