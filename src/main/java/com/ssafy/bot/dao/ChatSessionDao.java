package com.ssafy.bot.dao;

import com.ssafy.bot.domain.ChatSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ChatSessionDao {

    int insert(ChatSession session);

    Optional<ChatSession> findById(@Param("sessionId") Long sessionId);

    List<ChatSession> findByUserId(@Param("userId") String userId);

    int touch(@Param("sessionId") Long sessionId);

    /**
     * /clear: hard delete. ON DELETE SET NULL 로 chat_messages.session_id 는 자동 NULL 처리.
     */
    int deleteById(@Param("sessionId") Long sessionId);
}
