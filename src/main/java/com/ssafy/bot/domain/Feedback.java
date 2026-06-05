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
public class Feedback {

    private Long id;
    private Long messageId;
    private String userId;
    private FeedbackRating rating;
    private FeedbackReason reason;
    private String comment;
    private Instant createdAt;
}
