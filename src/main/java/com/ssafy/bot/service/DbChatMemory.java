package com.ssafy.bot.service;

import com.ssafy.bot.dao.ChatMessagDao;
import com.ssafy.bot.domain.MessageRole;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Spring AI ChatMemory를 기존 chat_messages 테이블로 구현한다.
 *
 * add()는 의도적으로 no-op: userId·modelName 등 추가 필드가 필요한 저장은
 * BotService에서 직접 처리한다. MessageChatMemoryAdvisor가 응답 후 add()를
 * 호출하더라도 이중 저장이 발생하지 않는다.
 *
 * 이력 윈도우 크기는 app.chat-context.recent-message-limit으로 설정하며,
 * ChatMemory.get(conversationId)는 lastN 파라미터를 받지 않으므로 이 클래스 내부에서 자른다.
 */
@Component
public class DbChatMemory implements ChatMemory {

    private final ChatMessagDao chatMessageDao;

    @Value("${app.chat-context.recent-message-limit:10}")
    private int historySize;

    public DbChatMemory(ChatMessagDao chatMessageDao) {
        this.chatMessageDao = chatMessageDao;
    }

    @Override
    public void add(String conversationId, List<Message> messages) {
        // BotService.ask()에서 도메인 필드를 포함해 직접 저장하므로 여기서는 아무것도 하지 않는다.
    }

    @Override
    public List<Message> get(String conversationId) {
        Long sessionId = Long.parseLong(conversationId);
        List<com.ssafy.bot.domain.ChatMessage> stored = chatMessageDao.findBySessionId(sessionId);

        int start = Math.max(0, stored.size() - historySize);
        return stored.subList(start, stored.size()).stream()
                .map(this::toMessage)
                .toList();
    }

    @Override
    public void clear(String conversationId) {
        // 세션 삭제는 BotController.clear()에서 chatSessionDao를 통해 처리한다.
    }

    private Message toMessage(com.ssafy.bot.domain.ChatMessage msg) {
        return msg.getRole() == MessageRole.USER
                ? new UserMessage(msg.getContent())
                : new AssistantMessage(msg.getContent());
    }
}