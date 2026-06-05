-- MySQL 8.x schema for SsafyBot
-- /clear 동작: chat_session 행은 hard delete, 메시지는 session_id NULL 로 남김.

-- 접속 URL이 이미 ssafybot 스키마를 지정하므로 DB 는 사전에 존재해야 함.
-- spring.sql.init.mode=always 로 매 기동마다 실행되므로 IF NOT EXISTS 로 멱등 처리.
CREATE DATABASE IF NOT EXISTS ssafybot;
USE ssafybot;

CREATE TABLE IF NOT EXISTS `user` (
    user_id       VARCHAR(40)  NOT NULL,
    password      VARCHAR(255) NULL,
    email         VARCHAR(255) NOT NULL,
    nickname      VARCHAR(50)  NOT NULL,
    auth_provider ENUM('LOCAL', 'KAKAO', 'HYBRID') NOT NULL DEFAULT 'LOCAL',
    created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at    DATETIME(6)  NULL,
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_user_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- social_accounts
CREATE TABLE IF NOT EXISTS social_accounts (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    user_id          VARCHAR(40)  NOT NULL,
    provider         ENUM('KAKAO') NOT NULL,
    provider_user_id VARCHAR(100) NOT NULL,
    access_token     TEXT         NULL,
    refresh_token    TEXT         NULL,
    connected_at     DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_social_provider_uid (provider, provider_user_id),
    KEY idx_social_user (user_id),
    CONSTRAINT fk_social_user FOREIGN KEY (user_id) REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- chat_session
CREATE TABLE IF NOT EXISTS chat_session (
    session_id BIGINT      NOT NULL AUTO_INCREMENT,
    user_id    VARCHAR(40) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    PRIMARY KEY (session_id),
    KEY idx_session_user (user_id),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- chat_messages
-- session_id 는 nullable. /clear 시 chat_session 이 삭제되어도 메시지는 남고 session_id 는 NULL 로 세팅.
-- user_id 는 메시지 소유자를 직접 추적하기 위해 비정규화 컬럼으로 추가.
CREATE TABLE IF NOT EXISTS chat_messages (
    message_id       BIGINT       NOT NULL AUTO_INCREMENT,
    session_id       BIGINT       NULL,
    user_id          VARCHAR(40)  NOT NULL,
    role             ENUM('USER', 'MODEL', 'SYSTEM') NOT NULL,
    content          TEXT         NOT NULL,
    model_name       VARCHAR(100) NULL,
    similarity_score FLOAT        NULL,
    created_at       DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (message_id),
    KEY idx_msg_session (session_id),
    KEY idx_msg_user (user_id),
    KEY idx_msg_created (created_at),
    CONSTRAINT fk_msg_session FOREIGN KEY (session_id) REFERENCES chat_session (session_id) ON DELETE SET NULL,
    CONSTRAINT fk_msg_user    FOREIGN KEY (user_id)    REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- feedback
CREATE TABLE IF NOT EXISTS feedback (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    message_id BIGINT       NOT NULL,
    user_id    VARCHAR(40)  NOT NULL,
    rating     ENUM('LIKE', 'DISLIKE') NOT NULL,
    -- DISLIKE 시 선택하는 이유 칩(정보 부정확 / 못 찾음 / 엉뚱함). LIKE 면 NULL.
    reason     ENUM('INACCURATE', 'NOT_FOUND', 'IRRELEVANT') NULL,
    comment    VARCHAR(500) NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    -- 메시지 1개당 피드백 1개 
    UNIQUE KEY uk_feedback_msg (message_id),
    KEY idx_feedback_user (user_id),
    CONSTRAINT fk_feedback_msg  FOREIGN KEY (message_id) REFERENCES chat_messages (message_id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_user FOREIGN KEY (user_id)    REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- suggestion (건의사항)
-- 특정 메시지와 무관함!!
-- 사용자가 삭제돼도 건의는 보존하기 위해 NULL 허용 + ON DELETE SET NULL.
CREATE TABLE IF NOT EXISTS suggestion (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    user_id    VARCHAR(40)   NULL,
    -- 건의 유형: FEATURE(기능 제안) / BUG(오류 신고) / CONTENT(내용·답변 품질) / ETC(기타)
    category   ENUM('FEATURE', 'BUG', 'CONTENT', 'ETC') NOT NULL DEFAULT 'ETC',
    content    VARCHAR(2000) NOT NULL,
    -- 회신 받을 이메일 (선택)
    contact    VARCHAR(255)  NULL,
    -- 관리자 처리 상태: OPEN(접수) / REVIEWED(검토함) / DONE(반영함)
    status     ENUM('OPEN', 'REVIEWED', 'DONE') NOT NULL DEFAULT 'OPEN',
    created_at DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_suggestion_user (user_id),
    KEY idx_suggestion_created (created_at),
    CONSTRAINT fk_suggestion_user FOREIGN KEY (user_id)
        REFERENCES `user` (user_id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- refresh_tokens (JWT refresh 토큰 저장용)
CREATE TABLE IF NOT EXISTS refresh_tokens (
    token_id   BIGINT       NOT NULL AUTO_INCREMENT,
    user_id    VARCHAR(40)  NOT NULL,
    token_hash VARCHAR(255) NOT NULL,
    expires_at DATETIME(6)  NOT NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    revoked_at DATETIME(6)  NULL,
    PRIMARY KEY (token_id),
    UNIQUE KEY uk_refresh_token_hash (token_hash),
    KEY idx_refresh_user (user_id),
    CONSTRAINT fk_refresh_user FOREIGN KEY (user_id) REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 답변이 참조한 자료 (`rank` 는 MySQL 예약어라 백틱 필수)
-- kind: 답변이 근거한 출처 계층.
--   CRAWL = SSAFY 공식사이트 실시간 크롤링(공지/FAQ)
--   QA    = 오픈채팅방 Q&A 페어(벡터DB)   ← answer_speaker/answer_time/cohort 사용
--   DOC   = 내부 문서 청크(벡터DB)
--   WEB   = 일반 웹 검색(Serper)
--   LLM   = 모델 자체 답변(출처 없음)
CREATE TABLE IF NOT EXISTS qa_references (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    message_id     BIGINT       NOT NULL,
    source         VARCHAR(500) NULL,
    kind           ENUM('CRAWL', 'QA', 'DOC', 'WEB', 'LLM') NOT NULL,
    question       TEXT         NULL,
    answer         TEXT         NULL,
    -- QA(오픈채팅) 출처일 때 누가/언제/몇 기에 답했는지 (그 외 kind 는 NULL)
    answer_speaker VARCHAR(100) NULL,
    answer_time    VARCHAR(60)  NULL,
    cohort         VARCHAR(40)  NULL,
    similarity     FLOAT        NULL,
    `rank`         SMALLINT     NULL,
    PRIMARY KEY (id),
    KEY idx_qaref_msg (message_id),
    CONSTRAINT fk_qaref_msg FOREIGN KEY (message_id) REFERENCES chat_messages (message_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
