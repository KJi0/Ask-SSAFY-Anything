package com.ssafy.bot.controller;

import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.dao.ChatSessionDao;
import com.ssafy.bot.dao.FeedbackDao;
import com.ssafy.bot.dao.SuggestionDao;
import com.ssafy.bot.domain.ChatSession;
import com.ssafy.bot.domain.Feedback;
import com.ssafy.bot.domain.FeedbackRating;
import com.ssafy.bot.domain.FeedbackReason;
import com.ssafy.bot.domain.MessageRole;
import com.ssafy.bot.domain.Suggestion;
import com.ssafy.bot.domain.SuggestionCategory;
import com.ssafy.bot.dto.AskResponse;
import com.ssafy.bot.dto.ChatMessageResponse;
import com.ssafy.bot.dto.ChatSessionResponse;
import com.ssafy.bot.dto.FeedbackRequest;
import com.ssafy.bot.dto.SuggestionRequest;
import com.ssafy.bot.exception.UnauthorizedException;
import com.ssafy.bot.service.BotService;
import com.ssafy.bot.service.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

// 삭제된 의존성: ConversationContextService, RagClientService, QaReferenceDao
// → BotService로 통합

@RestController
public class BotController {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String SESSION_ATTR = "chatSessionId";

    private final BotService botService;
    private final JwtService jwtService;
    private final ChatSessionDao chatSessionDao;
    private final ChatMessagDao chatMessageDao;
    private final FeedbackDao feedbackDao;
    private final SuggestionDao suggestionDao;

    public BotController(
            BotService botService,
            JwtService jwtService,
            ChatSessionDao chatSessionDao,
            ChatMessagDao chatMessageDao,
            FeedbackDao feedbackDao,
            SuggestionDao suggestionDao
    ) {
        this.botService = botService;
        this.jwtService = jwtService;
        this.chatSessionDao = chatSessionDao;
        this.chatMessageDao = chatMessageDao;
        this.feedbackDao = feedbackDao;
        this.suggestionDao = suggestionDao;
    }

    // @Transactional 제거: 느린 RAG+LLM 파이프라인을 트랜잭션 밖에서 실행해 DB 커넥션을
    // 오래 점유하지 않도록 한다. DB 쓰기 원자성은 BotService 내부의 짧은 트랜잭션이 보장한다.
    @GetMapping("/ask")
    public AskResponse ask(
            @RequestParam String question,
            HttpServletRequest request,
            HttpSession session
    ) {
        String userId = currentUserId(request);
        Long sessionId = ensureSession(session, userId);
        
        // String modifiedQuestion = "SSAFY " + question;
        // return botService.ask(modifiedQuestion, sessionId, userId);
        return botService.ask(question, sessionId, userId);
    }

    @GetMapping("/api/chat/sessions")
    public List<ChatSessionResponse> sessions(HttpServletRequest request) {
        return chatSessionDao.findByUserId(currentUserId(request)).stream()
                .map(ChatSessionResponse::from)
                .toList();
    }

    @PostMapping("/api/chat/sessions")
    @Transactional
    public ChatSessionResponse createSession(HttpServletRequest request, HttpSession httpSession) {
        String userId = currentUserId(request);
        ChatSession created = ChatSession.builder().userId(userId).build();
        chatSessionDao.insert(created);
        httpSession.setAttribute(SESSION_ATTR, created.getSessionId());
        return ChatSessionResponse.from(created);
    }

    @GetMapping("/api/chat/sessions/{sessionId}/messages")
    public List<ChatMessageResponse> sessionMessages(
            @PathVariable Long sessionId,
            HttpServletRequest request,
            HttpSession httpSession
    ) {
        String userId = currentUserId(request);
        ChatSession session = chatSessionDao.findById(sessionId)
                .filter(s -> userId.equals(s.getUserId()))
                .orElseThrow(UnauthorizedException::new);

        httpSession.setAttribute(SESSION_ATTR, session.getSessionId());
        return chatMessageDao.findBySessionIdWithFeedback(session.getSessionId()).stream()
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
        Object stored = httpSession.getAttribute(SESSION_ATTR);
        if (stored instanceof Long current && current.equals(chatSession.getSessionId())) {
            httpSession.removeAttribute(SESSION_ATTR);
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
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "messageId, rating은 필수입니다.");
        }
        com.ssafy.bot.domain.ChatMessage message = chatMessageDao.findById(req.messageId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "메시지를 찾을 수 없습니다."));

        if (!userId.equals(message.getUserId()) || message.getRole() != MessageRole.MODEL) {
            throw new UnauthorizedException();
        }

        FeedbackRating rating = parseEnum(FeedbackRating.class, req.rating(), "rating");
        FeedbackReason reason = null;
        if (rating == FeedbackRating.DISLIKE && req.reason() != null && !req.reason().isBlank()) {
            reason = parseEnum(FeedbackReason.class, req.reason(), "reason");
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

    /**
     * 건의사항 제출. content는 필수, category는 선택(기본 ETC), contact(회신 이메일)는 선택.
     */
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
    @GetMapping(value = "/clear", produces = MediaType.TEXT_PLAIN_VALUE)
    @Transactional
    public String clear(HttpServletRequest request, HttpSession session) {
        String userId = currentUserId(request);
        Object stored = session.getAttribute(SESSION_ATTR);
        if (stored instanceof Long sessionId) {
            chatSessionDao.findById(sessionId)
                    .filter(s -> userId.equals(s.getUserId()))
                    .ifPresent(s -> chatSessionDao.softDelete(s.getSessionId()));
        }
        session.invalidate();
        return "New chat started.";
    }

    // ── 내부 헬퍼 ─────────────────────────────────────────────────────────────

    private String currentUserId(HttpServletRequest request) {
        String header = request.getHeader(AUTH_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) throw new UnauthorizedException();
        return jwtService.verifyAndGetUserId(header.substring(BEARER_PREFIX.length()).trim());
    }

    private Long ensureSession(HttpSession httpSession, String userId) {
        Object stored = httpSession.getAttribute(SESSION_ATTR);
        if (stored instanceof Long existing) {
            boolean valid = chatSessionDao.findById(existing)
                    .map(s -> userId.equals(s.getUserId()))
                    .orElse(false);
            if (valid) return existing;
        }
        ChatSession created = ChatSession.builder().userId(userId).build();
        chatSessionDao.insert(created);
        Long sessionId = created.getSessionId();
        httpSession.setAttribute(SESSION_ATTR, sessionId);
        return sessionId;
    }

    private <E extends Enum<E>> E parseEnum(Class<E> type, String value, String fieldName) {
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, fieldName + " 값이 올바르지 않습니다.");
        }
    }
}