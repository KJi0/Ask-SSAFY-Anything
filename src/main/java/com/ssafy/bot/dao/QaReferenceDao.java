package com.ssafy.bot.dao;

import com.ssafy.bot.domain.QaReference;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface QaReferenceDao {

    int insert(QaReference reference);

    int insertBatch(@Param("list") List<QaReference> references);

    List<QaReference> findByMessageId(@Param("messageId") Long messageId);

    int deleteByMessageId(@Param("messageId") Long messageId);
}
