package com.ssafy.bot.dto;

import java.util.List;

/** Python /retrieve 엔드포인트 응답 래퍼. */
public record RetrieveResponse(List<RagReference> candidates) {}