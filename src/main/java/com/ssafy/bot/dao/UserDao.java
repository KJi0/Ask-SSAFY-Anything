package com.ssafy.bot.dao;

import com.ssafy.bot.domain.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Optional;

@Mapper
public interface UserDao {

    int insert(User user);

    Optional<User> findActiveByEmail(@Param("email") String email);

    Optional<User> findActiveById(@Param("userId") String userId);

    int anonymizeAndSoftDelete(@Param("userId") String userId);
}
