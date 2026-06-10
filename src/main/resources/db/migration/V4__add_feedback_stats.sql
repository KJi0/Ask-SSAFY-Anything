-- 피드백 집계 결과 테이블 (Flyway V4)
-- Spring Batch(FeedbackAggregationJob)가 매일 전체 재계산해서 채운다.
-- 귀속 규칙: "답변에 가장 큰 영향을 준 출처(top-1) = qa_references.rank = 0" 에만 피드백을 귀속.
--   (한 답변은 한 티어에서 나오고, 메시지당 rank=0 reference 는 1개라 중복 카운트가 없다)
-- 비율(like_ratio)은 라플라스 보정 (likes+1)/(total+2) → 표본이 적으면 0.5(중립)로 수렴.

-- 1) 출처 종류(kind)별 집계: "어느 출처 종류를 신뢰할 수 있나" + DISLIKE 사유 분해
CREATE TABLE IF NOT EXISTS feedback_stats_by_kind (
    kind                 ENUM('CRAWL', 'QA', 'DOC', 'WEB', 'LLM') NOT NULL,
    total                INT         NOT NULL DEFAULT 0,
    like_count           INT         NOT NULL DEFAULT 0,
    dislike_count        INT         NOT NULL DEFAULT 0,
    -- DISLIKE 사유 분해 (FeedbackReason enum 기준)
    not_found_count      INT         NOT NULL DEFAULT 0,
    wrong_answer_count   INT         NOT NULL DEFAULT 0,
    unclear_source_count INT         NOT NULL DEFAULT 0,
    low_trust_count      INT         NOT NULL DEFAULT 0,
    -- 라플라스 보정 LIKE 비율
    like_ratio           FLOAT       NOT NULL DEFAULT 0.5,
    updated_at           DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 2) 유사도 구간(sim_bucket)별 집계: "유사도가 높으면 정말 좋은 답인가" = 임계값 캘리브레이션
--    sim_bucket = FLOOR(similarity * 10)  → 5=[0.5,0.6) ... 9=[0.9,1.0), 10=1.0
--    유사도가 NULL 인 출처(웹/LLM/크롤링 단계)는 집계 대상에서 제외된다.
CREATE TABLE IF NOT EXISTS feedback_stats_by_similarity (
    sim_bucket    TINYINT     NOT NULL,
    total         INT         NOT NULL DEFAULT 0,
    like_count    INT         NOT NULL DEFAULT 0,
    dislike_count INT         NOT NULL DEFAULT 0,
    like_ratio    FLOAT       NOT NULL DEFAULT 0.5,
    updated_at    DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (sim_bucket)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
