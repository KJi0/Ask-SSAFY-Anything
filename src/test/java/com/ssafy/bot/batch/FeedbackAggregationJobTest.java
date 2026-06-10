package com.ssafy.bot.batch;

import static org.assertj.core.api.Assertions.assertThat;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.test.JobLauncherTestUtils;
import org.springframework.batch.test.context.SpringBatchTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * 피드백 집계 job 통합 테스트.
 *
 * 별도 MySQL 스키마(ssafybot_test)에 Flyway(V1~V5)를 그대로 적용한 뒤, 시드 데이터를 넣고
 * feedbackAggregationJob 을 실행해 두 집계 테이블의 결과를 검증한다.
 * 집계 SQL 이 MySQL 전용 문법(SUM(boolean), ENUM, NOW(6))이라 H2 대신 실제 MySQL 을 쓴다.
 *
 * 실행 전제:
 *  - 로컬 MySQL 이 떠 있어야 한다(application-test.properties 의 접속 정보).
 *  - 스키마 ssafybot_test 는 createDatabaseIfNotExist=true 로 자동 생성된다.
 *
 * 귀속 규칙 확인 포인트:
 *  - feedback 은 그 답변의 top-1 출처(qa_references.rank=0)에만 귀속된다.
 *  - 유사도 NULL 출처(WEB 등)는 kind 집계엔 잡히지만 similarity 집계에선 빠진다.
 */
@SpringBootTest
@SpringBatchTest
@ActiveProfiles("test")
class FeedbackAggregationJobTest {

    @Autowired
    private JobLauncherTestUtils jobLauncherTestUtils;

    private JdbcTemplate jdbc;

    @Autowired
    void setDataSource(DataSource dataSource) {
        this.jdbc = new JdbcTemplate(dataSource);
    }

    @BeforeEach
    void seed() {
        // 멱등하게 비우고 다시 시드 (FK 순서 주의)
        jdbc.update("DELETE FROM feedback");
        jdbc.update("DELETE FROM qa_references");
        jdbc.update("DELETE FROM chat_messages");
        jdbc.update("DELETE FROM `user`");

        jdbc.update("INSERT INTO `user` (user_id, email, nickname) VALUES ('tester', 't@t.com', 'tester')");

        // (messageId, kind, similarity, rating, reason)
        //  - reason 은 현재 DB ENUM('INACCURATE','NOT_FOUND','IRRELEVANT') 만 허용 → NOT_FOUND 만 사용
        seedCase(1L, "QA",  0.85, "LIKE",    null);          // bucket 8
        seedCase(2L, "QA",  0.55, "DISLIKE", "NOT_FOUND");   // bucket 5
        seedCase(3L, "DOC", 0.72, "LIKE",    null);          // bucket 7
        seedCase(4L, "WEB", null, "DISLIKE", "NOT_FOUND");   // 유사도 NULL → similarity 집계 제외
        seedCase(5L, "QA",  0.88, "LIKE",    null);          // bucket 8
    }

    private void seedCase(Long messageId, String kind, Double similarity, String rating, String reason) {
        jdbc.update(
                "INSERT INTO chat_messages (message_id, user_id, role, content, similarity_score) " +
                        "VALUES (?, 'tester', 'MODEL', 'answer', ?)",
                messageId, similarity);
        // top-1 출처 = rank 0
        jdbc.update(
                "INSERT INTO qa_references (message_id, source, kind, similarity, `rank`) " +
                        "VALUES (?, ?, ?, ?, 0)",
                messageId, kind + "-source", kind, similarity);
        jdbc.update(
                "INSERT INTO feedback (message_id, user_id, rating, reason) VALUES (?, 'tester', ?, ?)",
                messageId, rating, reason);
    }

    @Test
    void aggregatesByKindAndSimilarity() throws Exception {
        JobExecution exec = jobLauncherTestUtils.launchJob(new JobParametersBuilder()
                .addLong("runAt", System.currentTimeMillis())
                .toJobParameters());

        assertThat(exec.getStatus()).isEqualTo(BatchStatus.COMPLETED);

        // ── kind 집계 ───────────────────────────────────────────
        // QA: 3건(LIKE 2, DISLIKE 1, NOT_FOUND 1), ratio=(2+1)/(3+2)=0.6
        assertKind("QA", 3, 2, 1, 1, 0.6);
        // DOC: 1건(LIKE 1), ratio=(1+1)/(1+2)=0.6667
        assertKind("DOC", 1, 1, 0, 0, 2.0 / 3);
        // WEB: 1건(DISLIKE 1, NOT_FOUND 1), ratio=(0+1)/(1+2)=0.3333
        assertKind("WEB", 1, 0, 1, 1, 1.0 / 3);

        // ── similarity 집계 (NULL 인 WEB 제외, 총 4건) ──────────────
        // bucket 8: m1+m5 → 2건, LIKE 2, ratio=(2+1)/(2+2)=0.75
        assertSim(8, 2, 2, 0, 0.75);
        // bucket 7: m3 → 1건, LIKE 1, ratio=2/3
        assertSim(7, 1, 1, 0, 2.0 / 3);
        // bucket 5: m2 → 1건, DISLIKE 1, ratio=1/3
        assertSim(5, 1, 0, 1, 1.0 / 3);

        // WEB(유사도 NULL)은 similarity 집계에 없어야 한다
        Integer simRows = jdbc.queryForObject("SELECT COUNT(*) FROM feedback_stats_by_similarity", Integer.class);
        assertThat(simRows).isEqualTo(3);
        // kind 집계는 WEB 포함 3종류
        Integer kindRows = jdbc.queryForObject("SELECT COUNT(*) FROM feedback_stats_by_kind", Integer.class);
        assertThat(kindRows).isEqualTo(3);
    }

    private void assertKind(String kind, int total, int like, int dislike, int notFound, double ratio) {
        var row = jdbc.queryForMap(
                "SELECT total, like_count, dislike_count, not_found_count, like_ratio " +
                        "FROM feedback_stats_by_kind WHERE kind = ?", kind);
        assertThat(((Number) row.get("total")).intValue()).as("%s total", kind).isEqualTo(total);
        assertThat(((Number) row.get("like_count")).intValue()).as("%s like", kind).isEqualTo(like);
        assertThat(((Number) row.get("dislike_count")).intValue()).as("%s dislike", kind).isEqualTo(dislike);
        assertThat(((Number) row.get("not_found_count")).intValue()).as("%s not_found", kind).isEqualTo(notFound);
        assertThat(((Number) row.get("like_ratio")).doubleValue()).as("%s ratio", kind).isCloseTo(ratio, org.assertj.core.data.Offset.offset(1e-4));
    }

    private void assertSim(int bucket, int total, int like, int dislike, double ratio) {
        var row = jdbc.queryForMap(
                "SELECT total, like_count, dislike_count, like_ratio " +
                        "FROM feedback_stats_by_similarity WHERE sim_bucket = ?", bucket);
        assertThat(((Number) row.get("total")).intValue()).as("bucket %d total", bucket).isEqualTo(total);
        assertThat(((Number) row.get("like_count")).intValue()).as("bucket %d like", bucket).isEqualTo(like);
        assertThat(((Number) row.get("dislike_count")).intValue()).as("bucket %d dislike", bucket).isEqualTo(dislike);
        assertThat(((Number) row.get("like_ratio")).doubleValue()).as("bucket %d ratio", bucket).isCloseTo(ratio, org.assertj.core.data.Offset.offset(1e-4));
    }
}
