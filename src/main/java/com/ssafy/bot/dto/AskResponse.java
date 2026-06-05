package com.ssafy.bot.dto;

/**
 * /ask 응답. 답변 본문, 피드백을 붙일 봇 메시지 id, 그리고 출처 요약 태그.
 */
public record AskResponse(
        Long messageId,
        String answer,
        String source
) {
}
