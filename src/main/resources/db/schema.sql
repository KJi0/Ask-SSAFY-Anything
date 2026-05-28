-- MySQL 8.x schema for SsafyBot
-- /clear 동작: chat_session 행은 hard delete, 메시지는 session_id NULL 로 남김.

-- user
DROP DATABASE IF EXISTS ssafybot;
CREATE DATABASE ssafybot DEFAULT CHARACTER SET utf8mb4;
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
    comment    VARCHAR(500) NULL,
    created_at DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_feedback_msg_user (message_id, user_id),
    KEY idx_feedback_user (user_id),
    CONSTRAINT fk_feedback_msg  FOREIGN KEY (message_id) REFERENCES chat_messages (message_id) ON DELETE CASCADE,
    CONSTRAINT fk_feedback_user FOREIGN KEY (user_id)    REFERENCES `user` (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- refresh_tokens (ERD 외, JWT refresh 토큰 저장용)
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

-- qa_references (`rank` 는 MySQL 예약어라 백틱 필수)
CREATE TABLE IF NOT EXISTS qa_references (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    message_id BIGINT       NOT NULL,
    source     VARCHAR(500) NULL,
    kind       ENUM('QA', 'DOC') NOT NULL,
    question   TEXT         NULL,
    answer     TEXT         NULL,
    similarity FLOAT        NULL,
    `rank`     SMALLINT     NULL,
    PRIMARY KEY (id),
    KEY idx_qaref_msg (message_id),
    CONSTRAINT fk_qaref_msg FOREIGN KEY (message_id) REFERENCES chat_messages (message_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
