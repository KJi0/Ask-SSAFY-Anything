-- feedback.reason 추가 (Flyway V3)
-- DISLIKE 시 선택하는 이유 칩: INACCURATE(정보 부정확) / NOT_FOUND(못 찾음) / IRRELEVANT(엉뚱함). LIKE 면 NULL.
-- 이 컬럼이 빠져서 채팅 내역 조회(ChatMessageMapper 의 f.reason)가 'Unknown column' 으로 500 이 발생했다.
ALTER TABLE feedback
    ADD COLUMN reason ENUM('INACCURATE', 'NOT_FOUND', 'IRRELEVANT') NULL AFTER rating;
