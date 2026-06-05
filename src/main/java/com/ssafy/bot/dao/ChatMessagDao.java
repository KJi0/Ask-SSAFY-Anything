package com.ssafy.bot.dao;

import com.ssafy.bot.domain.ChatMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ChatMessagDao {

    int insert(ChatMessage message);

    Optional<ChatMessage> findById(@Param("messageId") Long messageId);

    List<ChatMessage> findBySessionId(@Param("sessionId") Long sessionId);

    /**
     * 메시지 + 피드백 상태(rating/reason)를 함께 조회. 프론트 렌더링용.
     */
    List<ChatMessage> findBySessionIdWithFeedback(@Param("sessionId") Long sessionId);

    List<ChatMessage> findByUserId(@Param("userId") String userId);

    /**
     * /clear 이후 session 이 사라진 메시지(session_id IS NULL) 조회용.
     */
    List<ChatMessage> findOrphanByUserId(@Param("userId") String userId);
}
