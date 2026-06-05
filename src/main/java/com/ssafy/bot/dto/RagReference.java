package com.ssafy.bot.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * RAG 서버(/integrated-chat)가 내려주는 출처 1건.
 * kind: "crawl" | "qa" | "doc" | "web" | "llm"
 * answer_speaker/answer_time/cohort 는 QA(오픈채팅) 출처에서만 채워진다.
 */
public record RagReference(
        String kind,
        String source,
        Double similarity,
        String question,
        String answer,
        @JsonProperty("answer_speaker") String answerSpeaker,
        @JsonProperty("answer_time") String answerTime,
        String cohort,
        Integer rank
) {
}
