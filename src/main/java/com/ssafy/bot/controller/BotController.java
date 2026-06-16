package com.ssafy.bot.controller;

import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.dao.ChatSessionDao;
import com.ssafy.bot.dao.FeedbackDao;
import com.ssafy.bot.dao.QaReferenceDao;
import com.ssafy.bot.dao.SuggestionDao;
import com.ssafy.bot.domain.ChatSession;
import com.ssafy.bot.domain.Feedback;
import com.ssafy.bot.domain.FeedbackRating;
import com.ssafy.bot.domain.FeedbackReason;
import com.ssafy.bot.domain.MessageRole;
import com.ssafy.bot.domain.QaReference;
import com.ssafy.bot.domain.ReferenceKind;
import com.ssafy.bot.domain.Suggestion;
import com.ssafy.bot.domain.SuggestionCategory;
import com.ssafy.bot.dto.AskResponse;
import com.ssafy.bot.dto.ChatMessage;
import com.ssafy.bot.dto.ChatMessageResponse;
import com.ssafy.bot.dto.ChatSessionResponse;
import com.ssafy.bot.dto.FeedbackRequest;
import com.ssafy.bot.dto.RagReference;
import com.ssafy.bot.dto.RagResult;
import com.ssafy.bot.dto.SuggestionRequest;
import com.ssafy.bot.exception.UnauthorizedException;
import com.ssafy.bot.service.ConversationContextService;
import com.ssafy.bot.service.JwtService;
import com.ssafy.bot.service.RagClientService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;

@RestController
public class BotController {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String SESSION_ID_ATTR = "chatSessionId";

    private final RagClientService ragClientService;
    private final JwtService jwtService;
    private final ChatSessionDao chatSessionDao;
    private final ChatMessagDao chatMessageDao;
    private final FeedbackDao feedbackDao;
    private final QaReferenceDao qaReferenceDao;
    private final ConversationContextService conversationContextService;
    private final SuggestionDao suggestionDao;
    private final String geminiModelName;

    public BotController(
            RagClientService ragClientService,
            JwtService jwtService,
            ChatSessionDao chatSessionDao,
            ChatMessagDao chatMessageDao,
            FeedbackDao feedbackDao,
            QaReferenceDao qaReferenceDao,
            ConversationContextService conversationContextService,
            SuggestionDao suggestionDao,
            @Value("${app.gemini.model:gemini-2.5-flash-lite}") String geminiModelName
    ) {
        this.ragClientService = ragClientService;
        this.jwtService = jwtService;
        this.chatSessionDao = chatSessionDao;
        this.chatMessageDao = chatMessageDao;
        this.feedbackDao = feedbackDao;
        this.qaReferenceDao = qaReferenceDao;
        this.conversationContextService = conversationContextService;
        this.suggestionDao = suggestionDao;
        this.geminiModelName = geminiModelName;
    }

    @ResponseBody
    @GetMapping("/ask")
    @Transactional
    public AskResponse ask(
            @RequestParam String question,
            HttpServletRequest request,
            HttpSession session
    ) {
        String userId = currentUserId(request);
        Long sessionId = ensureSession(session, userId);

        List<ChatMessage> history = conversationContextService.buildRagHistory(sessionId, question);

        chatMessageDao.insert(com.ssafy.bot.domain.ChatMessage.builder()
                .sessionId(sessionId)
                .userId(userId)
                .role(MessageRole.USER)
                .content(question)
                .build());

        RagResult rag = ragClientService.ask(history);
        String answer = rag.answer();

        com.ssafy.bot.domain.ChatMessage botMessage = com.ssafy.bot.domain.ChatMessage.builder()
                .sessionId(sessionId)
                .userId(userId)
                .role(MessageRole.MODEL)
                .content(answer)
                .modelName(geminiModelName)
                .similarityScore(topSimilarity(rag.references()))
                .build();
        chatMessageDao.insert(botMessage);

        saveReferences(botMessage.getMessageId(), rag.references());

        chatSessionDao.touch(sessionId);
        return new AskResponse(botMessage.getMessageId(), answer, rag.source());
    }

    /** RAG 출처들을 qa_references 에 저장. */
    private void saveReferences(Long messageId, List<RagReference> references) {
        if (references == null || references.isEmpty()) {
            return;
        }
        List<QaReference> rows = new ArrayList<>();
        for (RagReference r : references) {
            rows.add(QaReference.builder()
                    .messageId(messageId)
                    .source(r.source())
                    .kind(parseReferenceKind(r.kind()))
                    .question(r.question())
                    .answer(r.answer())
                    .answerSpeaker(r.answerSpeaker())
                    .answerTime(r.answerTime())
                    .cohort(r.cohort())
                    .similarity(r.similarity() != null ? r.similarity().floatValue() : null)
                    .rank(r.rank() != null ? r.rank().shortValue() : null)
                    .build());
        }
        qaReferenceDao.insertBatch(rows);
    }

    private ReferenceKind parseReferenceKind(String value) {
        if (value == null) {
            return ReferenceKind.LLM;
        }
        try {
            return ReferenceKind.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return ReferenceKind.LLM;
        }
    }

    private Float topSimilarity(List<RagReference> references) {
        if (references == null || references.isEmpty()) {
            return null;
        }
        Double similarity = references.get(0).similarity();
        return similarity != null ? similarity.floatValue() : null;
    }

    @ResponseBody
    @GetMapping("/api/chat/sessions")
    public List<ChatSessionResponse> sessions(HttpServletRequest request) {
        String userId = currentUserId(request);
        return chatSessionDao.findByUserId(userId).stream()
                .map(ChatSessionResponse::from)
                .toList();
    }

    @ResponseBody
    @PostMapping("/api/chat/sessions")
    @Transactional
    public ChatSessionResponse createSession(HttpServletRequest request, HttpSession httpSession) {
        String userId = currentUserId(request);
        ChatSession created = ChatSession.builder().userId(userId).build();
        chatSessionDao.insert(created);
        httpSession.setAttribute(SESSION_ID_ATTR, created.getSessionId());
        return ChatSessionResponse.from(created);
    }

    @ResponseBody
    @GetMapping("/api/chat/sessions/{sessionId}/messages")
    public List<ChatMessageResponse> sessionMessages(
            @PathVariable Long sessionId,
            HttpServletRequest request,
            HttpSession httpSession
    ) {
        String userId = currentUserId(request);
        ChatSession chatSession = chatSessionDao.findById(sessionId)
                .filter(s -> userId.equals(s.getUserId()))
                .orElseThrow(UnauthorizedException::new);

        httpSession.setAttribute(SESSION_ID_ATTR, chatSession.getSessionId());
        return chatMessageDao.findBySessionIdWithFeedback(chatSession.getSessionId()).stream()
                .map(ChatMessageResponse::from)
                .toList();
    }

    /**
     * 채팅방 목록 중 특정 채팅방을 소프트 삭제. 본인 소유 세션만 가능하며,
     * deleted_at 이 채워져 이후 목록/조회에서 제외(사용자에게 숨김)된다. 메시지는 보존된다.
     */
    @ResponseBody
    @DeleteMapping("/api/chat/sessions/{sessionId}")
    @Transactional
    public void deleteSession(
            @PathVariable Long sessionId,
            HttpServletRequest request,
            HttpSession httpSession
    ) {
        String userId = currentUserId(request);
        ChatSession chatSession = chatSessionDao.findById(sessionId)
                .filter(s -> userId.equals(s.getUserId()))
                .orElseThrow(UnauthorizedException::new);

        chatSessionDao.softDelete(chatSession.getSessionId());

        // 현재 HTTP 세션이 방금 삭제한 채팅방을 가리키고 있다면 끊어준다.
        Object stored = httpSession.getAttribute(SESSION_ID_ATTR);
        if (stored instanceof Long current && current.equals(chatSession.getSessionId())) {
            httpSession.removeAttribute(SESSION_ID_ATTR);
        }
    }

    /**
     * 봇 답변(MODEL 메시지)에 대한 피드백 제출. 메시지당 1개(upsert).
     * 본인 소유의 봇 메시지에만 가능.
     */
    @ResponseBody
    @PostMapping("/api/feedback")
    @Transactional
    public void submitFeedback(@RequestBody FeedbackRequest req, HttpServletRequest request) {
        String userId = currentUserId(request);

        if (req.messageId() == null || req.rating() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "messageId, rating 는 필수입니다.");
        }

        com.ssafy.bot.domain.ChatMessage message = chatMessageDao.findById(req.messageId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "메시지를 찾을 수 없습니다."));
        if (!userId.equals(message.getUserId()) || message.getRole() != MessageRole.MODEL) {
            throw new UnauthorizedException();
        }

        FeedbackRating rating = parseRating(req.rating());
        FeedbackReason reason = null;
        if (rating == FeedbackRating.DISLIKE && req.reason() != null && !req.reason().isBlank()) {
            reason = parseReason(req.reason());
        }
        String comment = (req.comment() != null && !req.comment().isBlank()) ? req.comment().trim() : null;

        feedbackDao.upsert(Feedback.builder()
                .messageId(req.messageId())
                .userId(userId)
                .rating(rating)
                .reason(reason)
                .comment(comment)
                .build());
    }

    private FeedbackRating parseRating(String value) {
        try {
            return FeedbackRating.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "rating 값이 올바르지 않습니다.");
        }
    }

    private FeedbackReason parseReason(String value) {
        try {
            return FeedbackReason.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "reason 값이 올바르지 않습니다.");
        }
    }

    /**
     * 건의사항 제출하기. 을 suggestion 테이블에 저장.
     * content 는 필수, category 는 선택(기본 ETC), contact(회신 이메일)는 선택.
     */
    @ResponseBody
    @PostMapping("/api/suggestions")
    @Transactional
    public void submitSuggestion(@RequestBody SuggestionRequest req, HttpServletRequest request) {
        String userId = currentUserId(request);

        if (req.content() == null || req.content().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "content 는 필수입니다.");
        }

        SuggestionCategory category = parseCategory(req.category());
        String content = req.content().trim();
        String contact = (req.contact() != null && !req.contact().isBlank()) ? req.contact().trim() : null;

        suggestionDao.insert(Suggestion.builder()
                .userId(userId)
                .category(category)
                .content(content)
                .contact(contact)
                .build());
    }

    private SuggestionCategory parseCategory(String value) {
        if (value == null || value.isBlank()) {
            return SuggestionCategory.ETC;
        }
        try {
            return SuggestionCategory.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "category 값이 올바르지 않습니다.");
        }
    }

    /**
     * /clear: 현재 보고 있는 chat_session 을 소프트 삭제(사용자에게 숨김)하고 새 채팅을 시작한다.
     * chat_messages 는 보존된다.
     */
    @ResponseBody
    @GetMapping(value = "/clear", produces = MediaType.TEXT_PLAIN_VALUE)
    @Transactional
    public String clear(HttpServletRequest request, HttpSession session) {
        String userId = currentUserId(request);
        Object stored = session.getAttribute(SESSION_ID_ATTR);
        if (stored instanceof Long sessionId) {
            chatSessionDao.findById(sessionId)
                    .filter(s -> userId.equals(s.getUserId()))
                    .ifPresent(s -> chatSessionDao.softDelete(s.getSessionId()));
        }
        session.invalidate();
        return "New chat started.";
    }

    private String currentUserId(HttpServletRequest request) {
        String header = request.getHeader(AUTH_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new UnauthorizedException();
        }
        return jwtService.verifyAndGetUserId(header.substring(BEARER_PREFIX.length()).trim());
    }

    private Long ensureSession(HttpSession httpSession, String userId) {
        Object stored = httpSession.getAttribute(SESSION_ID_ATTR);
        if (stored instanceof Long existing) {
            boolean stillValid = chatSessionDao.findById(existing)
                    .map(s -> userId.equals(s.getUserId()))
                    .orElse(false);
            if (stillValid) {
                return existing;
            }
        }
        ChatSession created = ChatSession.builder().userId(userId).build();
        chatSessionDao.insert(created);
        Long sessionId = created.getSessionId();
        httpSession.setAttribute(SESSION_ID_ATTR, sessionId);
        return sessionId;
    }

}
