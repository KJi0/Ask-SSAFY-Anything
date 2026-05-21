package com.ssafy.bot.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SocialAccount {

    private Long id;
    private String userId;
    private SocialProvider provider;
    private String providerUserId;
    private String accessToken;
    private String refreshToken;
    private Instant connectedAt;
}
