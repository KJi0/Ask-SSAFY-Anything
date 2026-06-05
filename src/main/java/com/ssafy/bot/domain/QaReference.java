package com.ssafy.bot.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QaReference {

    private Long id;
    private Long messageId;
    private String source;
    private ReferenceKind kind;
    private String question;
    private String answer;
    // QA(오픈채팅) 출처일 때만 채워짐
    private String answerSpeaker;
    private String answerTime;
    private String cohort;
    private Float similarity;
    private Short rank;
}
