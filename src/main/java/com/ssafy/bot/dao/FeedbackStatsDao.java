package com.ssafy.bot.dao;

import org.apache.ibatis.annotations.Mapper;

/**
 * 피드백 집계(feedback_stats_by_kind / feedback_stats_by_similarity) 적재용 매퍼.
 * 집계는 모두 DB 엔진의 GROUP BY 로 수행되고, 앱으로는 결과 행 수만 돌아온다.
 * 귀속 규칙: top-1 출처 = qa_references.rank = 0.
 */
@Mapper
public interface FeedbackStatsDao {

    /** kind 집계 테이블 비우기 (전체 재계산 전). */
    void clearKindStats();

    /** kind 별 like/dislike/사유 집계 후 적재. 반환값 = 생성된 행 수. */
    int aggregateByKind();

    /** similarity 구간 집계 테이블 비우기 (전체 재계산 전). */
    void clearSimilarityStats();

    /** sim_bucket 별 like/dislike 집계 후 적재. 반환값 = 생성된 행 수. */
    int aggregateBySimilarity();
}
