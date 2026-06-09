package com.ssafy.bot.batch;

import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 피드백 집계 잡을 주기 실행하는 스케줄러.
 * runAt(실행 시각)을 JobParameters 로 넣어 매번 새로운 JobInstance 가 되도록 한다
 * (같은 파라미터면 Spring Batch 가 중복 실행을 막기 때문).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class FeedbackAggregationScheduler {

    private final JobLauncher jobLauncher;
    private final Job feedbackAggregationJob;

    // 매일 새벽 4시에 집계
    @Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
    public void runDaily() {
        run();
    }

    /** 실제 실행. 운영 중 수동 트리거가 필요하면 이 메서드를 호출하면 된다. */
    public void run() {
        try {
            JobParameters params = new JobParametersBuilder()
                    .addLong("runAt", System.currentTimeMillis())
                    .toJobParameters();
            jobLauncher.run(feedbackAggregationJob, params);
        } catch (Exception e) {
            log.error("[FeedbackAggregation] 집계 잡 실행 실패", e);
        }
    }
}
