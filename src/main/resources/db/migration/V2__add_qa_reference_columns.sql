-- qa_references 확장 (Flyway V2)
-- kind 출처 계층 확대: CRAWL(공식사이트 크롤링) / QA(오픈채팅 Q&A) / DOC(내부문서) / WEB(웹검색) / LLM(모델자체)
-- QA 출처일 때 누가/언제/몇 기에 답했는지 추적할 컬럼 추가.
-- 이 변경이 빠져서 /ask 의 답변 저장(qa_references insert)이 실패하고 500 이 발생했다.
ALTER TABLE qa_references
    MODIFY kind ENUM('CRAWL', 'QA', 'DOC', 'WEB', 'LLM') NOT NULL,
    ADD COLUMN answer_speaker VARCHAR(100) NULL AFTER answer,
    ADD COLUMN answer_time    VARCHAR(60)  NULL AFTER answer_speaker,
    ADD COLUMN cohort         VARCHAR(40)  NULL AFTER answer_time;
