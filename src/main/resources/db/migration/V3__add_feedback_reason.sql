-- feedback.reason 추가 (Flyway V3)
-- DISLIKE 시 선택하는 이유 칩: NOT_FOUND(원하는 정보 못찾음) / WRONG_ANSWER(틀린 답변 신고) / UNCLEAR_SOURCE(출처 불분명) / LOW_TRUST(신뢰도 낮음). LIKE 면 NULL.
-- 이 컬럼이 빠져서 채팅 내역 조회(ChatMessageMapper 의 f.reason)가 'Unknown column' 으로 500 이 발생했다.
ALTER TABLE feedback
    ADD COLUMN reason ENUM('NOT_FOUND', 'WRONG_ANSWER', 'UNCLEAR_SOURCE', 'LOW_TRUST') NULL AFTER rating;
