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
public class Suggestion {

    private Long id;
    private String userId;
    private SuggestionCategory category;
    private String content;
    private String contact;
    private SuggestionStatus status;
    private Instant createdAt;
}
