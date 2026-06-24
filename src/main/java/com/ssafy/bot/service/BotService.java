package com.ssafy.bot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.dao.ChatSessionDao;
import com.ssafy.bot.dao.QaReferenceDao;
import com.ssafy.bot.domain.ChatMessage;
import com.ssafy.bot.domain.MessageRole;
import com.ssafy.bot.domain.QaReference;
import com.ssafy.bot.domain.ReferenceKind;
import com.ssafy.bot.dto.AskResponse;
import com.ssafy.bot.dto.RagReference;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 3단계 RAG 오케스트레이션 + Spring AI ChatClient 호출 + 메시지 저장을 담당한다.
 *
 * 각 단계는 LLM에 JSON 형식 응답({"relevant": bool, "answer": "..."})을 요청한다.
 * relevant=false면 다음 단계로 넘어간다. "정보 없음" 문자열 매칭 대신 구조화된
 * 필드로 판단하므로, LLM이 표현을 바꿔도("찾을 수 없습니다" / "답변드리기 어렵습니다" 등)
 * 안정적으로 동작한다.
 *
 *   1. 내부 벡터 DB (유사도 1차 필터 + LLM 관련성 판단)
 *   2. SSAFY 공식 게시판 크롤링
 *   3. 웹 검색 (Serper API)
 *   4. LLM 직접 답변 (최종 fallback, 항상 relevant=true로 간주)
 */
@Slf4j
@Service
public class BotService {

    private final ChatClient chatClient;
    private final DbChatMemory dbChatMemory;
    private final SsafyCrawlService crawlService;
    private final RagRetrievalService retrievalService;
    private final WebSearchService webSearchService;
    private final ChatMessagDao chatMessageDao;
    private final QaReferenceDao qaReferenceDao;
    private final ChatSessionDao chatSessionDao;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.gemini.model:gemini-2.5-flash-lite}")
    private String modelName;

    @Value("${app.rag.n-results:10}")
    private int nResults;

    @Value("${app.rag.similarity-threshold:0.52}")
    private double similarityThreshold;

    public BotService(
            ChatClient chatClient,
            DbChatMemory dbChatMemory,
            SsafyCrawlService crawlService,
            RagRetrievalService retrievalService,
            WebSearchService webSearchService,
            ChatMessagDao chatMessageDao,
            QaReferenceDao qaReferenceDao,
            ChatSessionDao chatSessionDao,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.chatClient = chatClient;
        this.dbChatMemory = dbChatMemory;
        this.crawlService = crawlService;
        this.retrievalService = retrievalService;
        this.webSearchService = webSearchService;
        this.chatMessageDao = chatMessageDao;
        this.qaReferenceDao = qaReferenceDao;
        this.chatSessionDao = chatSessionDao;
        this.objectMapper = objectMapper;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    // ── 내부 타입 ────────────────────────────────────────────────────────────

    /** LLM이 반환하는 구조화된 응답: 컨텍스트가 질문과 관련 있는지 + 실제 답변. */
    private record LlmResult(boolean relevant, String answer) {}

    private record AnswerResult(String answer, String source, List<RagReference> references) {}

    // ── 공개 API ─────────────────────────────────────────────────────────────

    /**
     * 질문에 대한 전체 RAG+LLM 파이프라인을 실행하고 메시지를 DB에 저장한다.
     *
     * 느린 RAG+LLM 파이프라인(resolveAnswer)이 DB 커넥션을 점유하지 않도록,
     * DB 쓰기만 짧은 트랜잭션 2개로 분리하고 그 사이에서 파이프라인을 실행한다.
     *   - 트랜잭션 1: 유저 메시지 저장
     *   - (트랜잭션 밖) RAG+LLM 파이프라인 실행
     *   - 트랜잭션 2: 봇 메시지 + references + 세션 touch (원자적)
     */
    public AskResponse ask(String question, Long sessionId, String userId) {
        // 트랜잭션 1: 유저 메시지 저장
        String augmentedQuestion = "SSAFY " + question;
        // 트랜잭션 1: 유저 메시지 저장 — 원본 question으로 저장
        transactionTemplate.executeWithoutResult(status ->
                chatMessageDao.insert(ChatMessage.builder()
                        .sessionId(sessionId).userId(userId)
                        .role(MessageRole.USER).content(question)
                        .build()));

        // 트랜잭션 밖: 느린 RAG+LLM 파이프라인 — augmentedQuestion으로 검색/추론
        AnswerResult result = resolveAnswer(augmentedQuestion, sessionId);
        log.info("[RAG] source={}", result.source());
        transactionTemplate.executeWithoutResult(status ->
                chatMessageDao.insert(ChatMessage.builder()
                        .sessionId(sessionId).userId(userId)
                        .role(MessageRole.USER).content(question)
                        .build()));

        // 트랜잭션 밖: 느린 RAG+LLM 파이프라인 (DB 커넥션 미점유)
        // AnswerResult result = resolveAnswer(question, sessionId);
        // log.info("[RAG] source={}", result.source());

        ChatMessage botMessage = ChatMessage.builder()
                .sessionId(sessionId).userId(userId)
                .role(MessageRole.MODEL).content(result.answer())
                .modelName(modelName)
                .similarityScore(topSimilarity(result.references()))
                .build();

        // 트랜잭션 2: 봇 메시지 + references + touch (한 트랜잭션으로 원자적 저장)
        transactionTemplate.executeWithoutResult(status -> {
            chatMessageDao.insert(botMessage);
            saveReferences(botMessage.getMessageId(), result.references());
            chatSessionDao.touch(sessionId);
        });

        return new AskResponse(botMessage.getMessageId(), result.answer(), result.source());
    }

    // ── 순차 RAG 파이프라인 ──────────────────────────────────────────────────

    private AnswerResult resolveAnswer(String question, Long sessionId) {
        // 1단계: 내부 벡터 DB 검색 (유사도 1차 필터 + LLM 관련성 판단)
        List<RagReference> candidates = retrievalService.retrieve(question, nResults);
        if (!candidates.isEmpty()) {
            log.info("[벡터검색] top similarity={}", candidates.get(0).similarity());
        }
        if (!candidates.isEmpty() && candidates.get(0).similarity() >= similarityThreshold) {
            String context = candidates.stream()
                    .map(this::formatCandidate)
                    .collect(Collectors.joining("\n\n"));
            String source = candidates.stream()
                    .map(RagReference::source)
                    .distinct()
                    .collect(Collectors.joining(", "));

            String prompt = """
            		당신은 삼성청년SW아카데미(SSAFY)에 대해 안내하는 전문 Q&A 챗봇입니다. 
                    아래 [참고 자료]를 바탕으로 질문에 답변하세요.

                    [참고 자료]
                    %s

                    [질문]
                    %s

                    참고 자료가 채팅 대화 형식이면, 사람들의 의견과 분위기를 정중하게 요약 및 재작성하세요.
                    """.formatted(context, question);

            LlmResult result = callLlmJson(prompt, question, sessionId);
            if (result.relevant()) {
                return new AnswerResult(result.answer(), source, candidates);
            }
        }

        // 2단계: SSAFY 공식 게시판 크롤링
        String crawlCtx = crawlService.crawl();
        if (!crawlCtx.isBlank()) {
            String prompt = """
                    당신은 삼성청년SW아카데미(SSAFY)에 대해 안내하는 전문 Q&A 챗봇입니다. 
                    아래 [참고 자료]는 SSAFY 게시판을 직접 크롤링한 결과입니다.
                    [참고 자료]를 바탕으로 질문에 답변하세요.

                    [참고 자료]
                    %s

                    [질문]
                    %s
                    """.formatted(crawlCtx, question);

            LlmResult result = callLlmJson(prompt, question, sessionId);
            if (result.relevant()) {
                return new AnswerResult(result.answer(), "ssafy.com (Crawled)", List.of());
            }
        }

        // 3단계: 웹 검색
        String webCtx = webSearchService.search(question);
        if (!webCtx.isBlank()) {
            String prompt = """
            		당신은 삼성청년SW아카데미(SSAFY)에 대해 안내하는 전문 Q&A 챗봇입니다. 
            		
					아래 제공된 [웹 검색 결과]를 분석하여 질문에 답변하세요. 
					답변을 작성할 때는 다음 규칙을 엄격히 준수해야 합니다:
					
					1. 컨텍스트 확인: [웹 검색 결과]가 SSAFY(삼성청년SW아카데미)와 관련된 유효한 정보인지 먼저 판단하세요.
					2. 답변 작성: SSAFY와 관련된 내용이라면, 해당 검색 결과만을 바탕으로 답변을 작성하고 반드시 출처 링크를 포함하세요.
					3. 무관한 정보 처리: [웹 검색 결과]가 SSAFY와 무관하거나 질문에 대한 답을 찾을 수 없는 경우, 검색 결과를 무시하고 답변하지 마세요.
					
					[웹 검색 결과]
					%s
					
					[질문]
					%s
                    """.formatted(webCtx, question);

            LlmResult result = callLlmJson(prompt, question, sessionId);
            if (result.relevant()) {
                return new AnswerResult(result.answer(), "Web Search", List.of());
            }
        }

        // 4단계: LLM 직접 답변 (최종 fallback)
        // 참고 자료가 없으므로 relevance 게이트(callLlmJson)를 쓰지 않는다.
        // 게이트를 쓰면 LLM이 "참고 자료 없음 → relevant:false, answer:''"로 빈 답변을 낼 수 있다.
        String answer = chatClient.prompt()
                .system("당신은 삼성청년SW아카데미(SSAFY)를 안내하는 전문 Q&A 챗봇입니다. \r\n"
                		+ "외부 검색 자료가 없으므로, 당신이 학습한 사전 지식만을 바탕으로 다음 규칙을 엄격히 준수하여 답변하세요:\r\n"
                		+ "\r\n"
                		+ "1. 주제 제한: 오직 'SSAFY(삼성청년SW아카데미)'와 직접적으로 관련된 질문에만 답변하세요.\r\n"
                		+ "2. 환각(Hallucination) 방지: SSAFY의 교육 과정, 지원 자격, 혜택 등 확실하고 검증된 사실에 대해서만 답변하세요. 불확실한 정보나 추측성 답변은 절대 금지합니다.\r\n"
                		+ "3. 예외 처리: 질문이 SSAFY와 무관하거나, SSAFY 관련 질문이더라도 당신의 사전 지식으로 정확한 답을 확신할 수 없다면, 억지로 지어내지 말고 반드시 아래 문구만 출력하세요.\r\n"
                		+ "\r\n"
                		+ "출력할 예외 메시지: \"죄송합니다. 제가 정확히 알지 못하거나 SSAFY와 무관한 내용입니다. SSAFY(삼성청년SW아카데미)의 교육 과정이나 지원 방법 등과 관련된 질문을 남겨주시면 답변해 드리겠습니다.\"\r\n"
                		+ "\r\n"
                		+ "[질문]\r\n"
                		+ "%s")
                .user(question)
                .advisors(MessageChatMemoryAdvisor.builder(dbChatMemory)
                        .conversationId(String.valueOf(sessionId))
                        .build())
                .call()
                .content();
        return new AnswerResult(answer, "Gemini", List.of());
    }

    /**
     * 시스템 프롬프트(컨텍스트)와 JSON 응답 지시를 포함한 user 메시지로 LLM을 호출하고 결과를 파싱한다.
     * JSON 지시를 user 메시지 끝에 두는 이유: system 메시지가 길어지면(컨텍스트+대화이력)
     * Gemini가 끝부분 형식 지시를 놓치는 경향이 있어, user 메시지에 직접 명시한다.
     */
    private LlmResult callLlmJson(String systemPrompt, String question, Long sessionId) {
        String userPrompt = """
                [질문]
                %s

                ─────
                위 [질문]에 대해 시스템 프롬프트의 [참고 자료]가 직접적으로 도움이 되는지 판단하세요.
                아래 JSON 형식으로만 응답하세요. 다른 설명, 코드블록, 줄바꿈 없이 한 줄의 순수 JSON만 출력하세요.

                관련 있는 경우: {"relevant": true, "answer": "참고 자료를 바탕으로 한 한국어 답변"}
                관련 없는 경우: {"relevant": false, "answer": ""}
                """.formatted(question);

        String raw = chatClient.prompt()
                .system(systemPrompt)
                .user(userPrompt)
                .advisors(MessageChatMemoryAdvisor.builder(dbChatMemory)
                        .conversationId(String.valueOf(sessionId))
                        .build())
                .call()
                .content();

        return parseLlmResult(raw);
    }

    /** Gemini가 코드블록이나 부가 설명을 덧붙이는 경우를 대비해 JSON 객체 부분만 추출 후 파싱한다. */
    private LlmResult parseLlmResult(String raw) {
        String cleaned = raw.strip();
        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replaceFirst("^```(json)?", "").replaceFirst("```$", "").strip();
        }

        // 첫 '{'부터 마지막 '}'까지만 추출 (앞뒤에 설명 텍스트가 붙은 경우 대비)
        int start = cleaned.indexOf('{');
        int end = cleaned.lastIndexOf('}');
        if (start != -1 && end != -1 && end > start) {
            cleaned = cleaned.substring(start, end + 1);
        }

        try {
            return objectMapper.readValue(cleaned, LlmResult.class);
        } catch (Exception e) {
            log.warn("LLM 응답 JSON 파싱 실패, 원문을 그대로 사용: {}", raw);
            return new LlmResult(true, raw);
        }
    }

    // ── 포맷 / 저장 헬퍼 ─────────────────────────────────────────────────────

    /**
     * doc 후보의 텍스트는 Python retriever가 question 필드에 매핑한다 (retriever.py 참고).
     */
    private String formatCandidate(RagReference c) {
        if ("qa".equals(c.kind())) {
            return "[질문 출처: %s | 유사도: %.2f]\nQ. %s\nA. %s"
                    .formatted(c.source(), c.similarity(), c.question(), c.answer());
        }
        return "[문서 출처: %s | 유사도: %.2f]\n%s"
                .formatted(c.source(), c.similarity(), c.question());
    }

    private void saveReferences(Long messageId, List<RagReference> references) {
        if (references == null || references.isEmpty()) return;
        List<QaReference> rows = references.stream()
                .map(r -> QaReference.builder()
                        .messageId(messageId)
                        .source(r.source())
                        .kind(parseKind(r.kind()))
                        .question(r.question())
                        .answer(r.answer())
                        .answerSpeaker(r.answerSpeaker())
                        .answerTime(r.answerTime())
                        .cohort(r.cohort())
                        .similarity(r.similarity() != null ? r.similarity().floatValue() : null)
                        .rank(r.rank() != null ? r.rank().shortValue() : null)
                        .build())
                .toList();
        qaReferenceDao.insertBatch(rows);
    }

    private ReferenceKind parseKind(String value) {
        if (value == null) return ReferenceKind.LLM;
        try {
            return ReferenceKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ReferenceKind.LLM;
        }
    }

    private Float topSimilarity(List<RagReference> references) {
        if (references == null || references.isEmpty()) return null;
        Double sim = references.get(0).similarity();
        return sim != null ? sim.floatValue() : null;
    }
}