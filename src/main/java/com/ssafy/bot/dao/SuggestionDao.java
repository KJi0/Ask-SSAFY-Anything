package com.ssafy.bot.dao;

import com.ssafy.bot.domain.Suggestion;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SuggestionDao {

    int insert(Suggestion suggestion);
}
