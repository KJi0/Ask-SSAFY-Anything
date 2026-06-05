package com.ssafy.bot.domain;

public enum ReferenceKind {
    CRAWL,  // SSAFY 공식사이트 크롤링(공지/FAQ)
    QA,     // 오픈채팅방 Q&A 페어 (answer_speaker/time/cohort 사용)
    DOC,    // 내부 문서 청크
    WEB,    // 일반 웹 검색(Serper)
    LLM     // 모델 자체 답변(출처 없음)
}
