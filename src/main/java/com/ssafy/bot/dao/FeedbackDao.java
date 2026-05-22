package com.ssafy.bot.dao;

import com.ssafy.bot.domain.Feedback;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface FeedbackDao {

    int upsert(Feedback feedback);

    Optional<Feedback> findByMessageAndUser(
            @Param("messageId") Long messageId,
            @Param("userId") String userId
    );

    List<Feedback> findByMessageId(@Param("messageId") Long messageId);

    int deleteByMessageAndUser(
            @Param("messageId") Long messageId,
            @Param("userId") String userId
    );
}
