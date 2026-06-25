package com.ssafy.bot.dao;

import com.ssafy.bot.domain.SocialAccount;
import com.ssafy.bot.domain.SocialProvider;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Optional;

@Mapper
public interface SocialAccountDao {

    int insert(SocialAccount socialAccount);

    Optional<SocialAccount> findByProviderAndProviderUserId(
            @Param("provider") SocialProvider provider,
            @Param("providerUserId") String providerUserId
    );

    List<SocialAccount> findByUserId(@Param("userId") String userId);

    int updateTokens(SocialAccount socialAccount);

    int deleteById(@Param("id") Long id);

    int deleteByUserId(@Param("userId") String userId);
}
