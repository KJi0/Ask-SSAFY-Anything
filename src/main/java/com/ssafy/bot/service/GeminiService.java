package com.ssafy.bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.ssafy.bot.dto.ChatMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class GeminiService {

    private final String apiKey;
    private final String model;
    private final RestClient client;

    public GeminiService(
            @Value("${app.gemini.api-key}") String apiKey,
            @Value("${app.gemini.base-url}") String baseUrl,
            @Value("${app.gemini.model}") String model
    ) {
        this.apiKey = apiKey;
        this.model = model;
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
    }

    public String ask(List<ChatMessage> history) {
        if (apiKey == null || apiKey.isBlank()) {
            return "GMS_KEY or GEMINI_API_KEY environment variable is not set.";
        }
        if (history == null || history.isEmpty()) {
            return "";
        }

        List<Map<String, Object>> contents = new ArrayList<>();
        for (ChatMessage message : history) {
            contents.add(Map.of(
                    "role", toGeminiRole(message.role()),
                    "parts", List.of(Map.of("text", message.content()))
            ));
        }

        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", "Answer in Korean. Be concise and helpful."))
                ),
                "contents", contents
        );

        JsonNode response = client.post()
                .uri("/models/{model}:generateContent", model)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        JsonNode parts = response == null ? null : response.at("/candidates/0/content/parts");
        if (parts == null || !parts.isArray() || parts.isEmpty()) {
            return "Gemini response is empty.";
        }

        StringBuilder answer = new StringBuilder();
        for (JsonNode part : parts) {
            if (part.has("text")) {
                answer.append(part.get("text").asText());
            }
        }
        return answer.isEmpty() ? "Gemini response is empty." : answer.toString();
    }

    private String toGeminiRole(String role) {
        return "model".equals(role) ? "model" : "user";
    }
}
