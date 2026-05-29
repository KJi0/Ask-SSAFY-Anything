package com.ssafy.bot.controller;

import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.dao.ChatSessionDao;
import com.ssafy.bot.domain.ChatSession;
import com.ssafy.bot.domain.MessageRole;
import com.ssafy.bot.dto.ChatMessage;
import com.ssafy.bot.dto.ChatMessageResponse;
import com.ssafy.bot.dto.ChatSessionResponse;
import com.ssafy.bot.exception.UnauthorizedException;
import com.ssafy.bot.service.JwtService;
import com.ssafy.bot.service.RagClientService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.stream.Collectors;

@RestController
public class BotController {

    private static final String AUTH_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String SESSION_ID_ATTR = "chatSessionId";

    private final RagClientService ragClientService;
    private final JwtService jwtService;
    private final ChatSessionDao chatSessionDao;
    private final ChatMessagDao chatMessageDao;
    private final String geminiModelName;

    public BotController(
            RagClientService ragClientService,
            JwtService jwtService,
            ChatSessionDao chatSessionDao,
            ChatMessagDao chatMessageDao,
            @Value("${app.gemini.model:gemini-2.5-flash-lite}") String geminiModelName
    ) {
        this.ragClientService = ragClientService;
        this.jwtService = jwtService;
        this.chatSessionDao = chatSessionDao;
        this.chatMessageDao = chatMessageDao;
        this.geminiModelName = geminiModelName;
    }

    @ResponseBody
    @GetMapping(value = "/ask", produces = MediaType.TEXT_PLAIN_VALUE)
    @Transactional
    public String ask(
            @RequestParam String question,
            HttpServletRequest request,
            HttpSession session
    ) {
        String userId = currentUserId(request);
        Long sessionId = ensureSession(session, userId);

        List<ChatMessage> history = loadHistory(sessionId);
        history.add(new ChatMessage("user", question));

        chatMessageDao.insert(com.ssafy.bot.domain.ChatMessage.builder()
                .sessionId(sessionId)
                .userId(userId)
                .role(MessageRole.USER)
                .content(question)
                .build());

        String answer = ragClientService.ask(history);

        chatMessageDao.insert(com.ssafy.bot.domain.ChatMessage.builder()
                .sessionId(sessionId)
                .userId(userId)
                .role(MessageRole.MODEL)
                .content(answer)
                .modelName(geminiModelName)
                .build());

        chatSessionDao.touch(sessionId);
        return answer;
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
        return chatMessageDao.findBySessionId(chatSession.getSessionId()).stream()
                .map(ChatMessageResponse::from)
                .toList();
    }

    /**
     * /clear: 현재 chat_session 행을 hard delete. chat_messages 는 ON DELETE SET NULL 로 남는다.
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
                    .ifPresent(s -> chatSessionDao.deleteById(s.getSessionId()));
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

    private List<ChatMessage> loadHistory(Long sessionId) {
        return chatMessageDao.findBySessionId(sessionId).stream()
                .map(m -> new ChatMessage(toRoleString(m.getRole()), m.getContent()))
                .collect(Collectors.toCollection(java.util.ArrayList::new));
    }

    private String toRoleString(MessageRole role) {
        return role == MessageRole.USER ? "user" : "model";
    }
}
