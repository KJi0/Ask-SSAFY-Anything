package com.ssafy.bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Serper API를 통해 구글 검색을 수행한다.
 * API 키 미설정 시 빈 문자열을 반환하며 예외를 던지지 않는다.
 */
@Slf4j
@Service
public class WebSearchService {

    private final RestClient restClient;
    private final String apiKey;

    @Value("${app.web-search.n-results:3}")
    private int nResults;

    public WebSearchService(@Value("${app.web-search.api-key:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = RestClient.builder()
                .baseUrl("https://google.serper.dev")
                .build();
    }

    /** 검색 결과를 "[제목](링크)\n스니펫" 형식으로 이어붙여 반환한다. */
    public String search(String query) {
        if (apiKey.isBlank()) {
            log.warn("SERPER_API_KEY 미설정 → 웹 검색 건너뜀");
            return "";
        }
        try {
            JsonNode data = restClient.post()
                    .uri("/search")
                    .header("X-API-KEY", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("q", query, "num", nResults, "gl", "kr", "hl", "ko"))
                    .retrieve()
                    .body(JsonNode.class);

            if (data == null || !data.has("organic") || data.get("organic").isEmpty()) {
                return "";
            }

            StringBuilder sb = new StringBuilder();
            int count = 0;
            for (JsonNode item : data.get("organic")) {
                if (count++ >= nResults) break;
                if (!sb.isEmpty()) sb.append("\n\n");
                sb.append("[%s](%s)\n%s".formatted(
                        item.path("title").asText(""),
                        item.path("link").asText(""),
                        item.path("snippet").asText("")));
            }
            return sb.toString();

        } catch (Exception e) {
            log.warn("웹 검색 실패: {}", e.getMessage());
            return "";
        }
    }
}