package com.ssafy.bot.batch;

import org.springframework.batch.core.StepContribution;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.stereotype.Component;

import com.ssafy.bot.dao.FeedbackStatsDao;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 피드백을 출처 종류(kind) / 유사도 구간(sim_bucket) 별로 집계하는 Tasklet.
 *
 * 집계는 DB 엔진의 GROUP BY 로 수행되므로(앱으로는 결과 몇 행만 반환) feedback 이
 * 수만~수백만 건이어도 row 를 JVM 으로 스트리밍하지 않는다. → 대용량에서도 Tasklet 이 적합.
 *
 * 전체 재계산(비우고 다시 집계): 피드백은 수정/삭제(rating 변경)될 수 있으므로
 * 증분 누적이 아니라 매번 새로 계산해야 정확하다. 멱등(idempotent).
 * Step 은 기본적으로 트랜잭션이라 DELETE + INSERT 가 한 트랜잭션으로 묶인다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedbackAggregationTasklet implements Tasklet {

    private final FeedbackStatsDao feedbackStatsDao;

    @Override
    public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) {
        feedbackStatsDao.clearKindStats();
        int kindRows = feedbackStatsDao.aggregateByKind();

        feedbackStatsDao.clearSimilarityStats();
        int simRows = feedbackStatsDao.aggregateBySimilarity();

        log.info("[FeedbackAggregation] 완료 — kind {}행, similarity {}행 적재", kindRows, simRows);
        return RepeatStatus.FINISHED;
    }
}
