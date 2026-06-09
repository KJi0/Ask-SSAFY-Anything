package com.ssafy.bot.batch;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 피드백 집계 배치 잡 정의.
 *
 * 단일 Step(Tasklet) 구조: 
 * 집계가 집합 SQL 한 방이라 chunk(reader/processor/writer)가 필요 없다. 
 * JobRepository / PlatformTransactionManager / JobLauncher 는 Spring Boot 의
 * 배치 자동 구성이 제공
 */
@Configuration
public class FeedbackAggregationBatchConfig {

    public static final String JOB_NAME = "feedbackAggregationJob";

    @Bean
    public Job feedbackAggregationJob(JobRepository jobRepository, Step aggregateFeedbackStatsStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(aggregateFeedbackStatsStep)
                .build();
    }

    @Bean
    public Step aggregateFeedbackStatsStep(JobRepository jobRepository,
                                           PlatformTransactionManager transactionManager,
                                           FeedbackAggregationTasklet tasklet) {
        return new StepBuilder("aggregateFeedbackStatsStep", jobRepository)
                .tasklet(tasklet, transactionManager)
                .build();
    }
}
