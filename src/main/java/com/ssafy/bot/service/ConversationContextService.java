package com.ssafy.bot.service;

import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.domain.MessageRole;
import com.ssafy.bot.dto.ChatMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ConversationContextService {

    private final ChatMessagDao chatMessageDao;
    private final int recentMessageLimit;

    public ConversationContextService(
            ChatMessagDao chatMessageDao,
            @Value("${app.chat-context.recent-message-limit:10}") int recentMessageLimit
    ) {
        this.chatMessageDao = chatMessageDao;
        this.recentMessageLimit = Math.max(0, recentMessageLimit);
    }

    public List<ChatMessage> buildRagHistory(Long sessionId, String question) {
        List<com.ssafy.bot.domain.ChatMessage> storedMessages = chatMessageDao.findBySessionId(sessionId);
        int previousMessageLimit = Math.max(0, recentMessageLimit - 1);
        int recentStart = Math.max(0, storedMessages.size() - previousMessageLimit);
        List<com.ssafy.bot.domain.ChatMessage> recentMessages = storedMessages.subList(recentStart, storedMessages.size());

        List<ChatMessage> ragHistory = recentMessages.stream()
                .map(this::toDto)
                .collect(java.util.stream.Collectors.toCollection(java.util.ArrayList::new));
        ragHistory.add(new ChatMessage("user", question));
        return ragHistory;
    }

    private ChatMessage toDto(com.ssafy.bot.domain.ChatMessage message) {
        return new ChatMessage(message.getRole() == MessageRole.USER ? "user" : "model", message.getContent());
    }
}
