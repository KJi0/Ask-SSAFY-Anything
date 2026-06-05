package com.ssafy.bot.dto;

import java.util.List;

/**
 * RAG 서버 응답 전체. answer(본문) + source(요약 태그) + references(구조화 출처).
 */
public record RagResult(
        String answer,
        String source,
        List<RagReference> references
) {
}
