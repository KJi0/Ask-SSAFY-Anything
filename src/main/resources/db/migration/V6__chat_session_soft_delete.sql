-- chat_session 소프트 삭제 지원.
-- 기존 /clear 는 hard delete 였으나, 특정 채팅방만 사용자에게서 숨기기 위해 deleted_at 컬럼을 추가한다.
-- deleted_at IS NOT NULL 인 세션은 목록/조회에서 제외되어 사용자에게 보이지 않는다.
ALTER TABLE chat_session
    ADD COLUMN deleted_at DATETIME(6) NULL AFTER updated_at;

-- 사용자별 활성 세션 조회 시 deleted_at 필터링을 위한 인덱스.
ALTER TABLE chat_session
    ADD KEY idx_session_user_deleted (user_id, deleted_at);
