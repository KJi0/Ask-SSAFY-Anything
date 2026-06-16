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
     * 특정 채팅방을 소프트 삭제. deleted_at 을 채워 목록/조회에서 제외(사용자에게 숨김).
     * chat_messages 는 그대로 보존된다.
     */
    int softDelete(@Param("sessionId") Long sessionId);
}
