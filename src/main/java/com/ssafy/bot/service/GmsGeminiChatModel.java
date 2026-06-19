package com.ssafy.bot.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.metadata.ChatGenerationMetadata;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * SSAFY GMS 프록시(gms.ssafy.io)를 통해 Gemini generateContent API를 호출하는 ChatModel 구현.
 *
 * Spring AI의 공식 google-genai 스타터는 base-url 커스터마이징을 지원하지 않아
 * (SDK가 항상 generativelanguage.googleapis.com에 직접 연결되어 무료 티어 quota에 걸림),
 * GMS 프록시 호출 로직을 직접 RestClient로 구현하고 ChatModel 인터페이스만 구현해
 * ChatClient/MessageChatMemoryAdvisor 등 Spring AI 추상화는 그대로 활용한다.
 */
@Component
public class GmsGeminiChatModel implements ChatModel {

    private final RestClient restClient;
    private final String model;

    public GmsGeminiChatModel(
            @Value("${app.gemini.api-key}") String apiKey,
            @Value("${app.gemini.base-url}") String baseUrl,
            @Value("${app.gemini.model}") String model,
            @Value("${app.gemini.connect-timeout-ms:5000}") long connectTimeoutMs,
            @Value("${app.gemini.read-timeout-ms:60000}") long readTimeoutMs
    ) {
        this.model = model;
        System.out.println("GMS apiKey prefix=" + (apiKey != null && apiKey.length() > 6 ? apiKey.substring(0, 6) : apiKey));
        System.out.println("GMS baseUrl=" + baseUrl);
        System.out.println("GMS model=" + model);

        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("x-goog-api-key", apiKey)
                .requestFactory(requestFactory)
                .build();
    }

    @Override
    public ChatResponse call(Prompt prompt) {
        List<Map<String, Object>> contents = new ArrayList<>();
        String systemText = null;

        for (Message message : prompt.getInstructions()) {
            if (message.getMessageType() == MessageType.SYSTEM) {
                // Gemini generateContent는 systemInstruction을 별도 필드로 받음.
                // 여러 system 메시지가 있으면 마지막 것으로 덮어씀(보통 1개만 존재).
                systemText = message.getText();
                continue;
            }
            contents.add(Map.of(
                    "role", toGeminiRole(message.getMessageType()),
                    "parts", List.of(Map.of("text", message.getText()))
            ));
        }

        Map<String, Object> body = (systemText != null)
                ? Map.of(
                        "systemInstruction", Map.of("parts", List.of(Map.of("text", systemText))),
                        "contents", contents)
                : Map.of("contents", contents);

        JsonNode response = restClient.post()
                .uri("/models/{model}:generateContent", model)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        String answer = extractText(response);
        Generation generation = new Generation(
                new AssistantMessage(answer),
                ChatGenerationMetadata.NULL
        );
        return new ChatResponse(List.of(generation));
    }

    private String extractText(JsonNode response) {
        JsonNode parts = response == null ? null : response.at("/candidates/0/content/parts");
        if (parts == null || !parts.isArray() || parts.isEmpty()) {
            return "Gemini 응답이 비어 있습니다.";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : parts) {
            if (part.has("text")) {
                sb.append(part.get("text").asText());
            }
        }
        return sb.isEmpty() ? "Gemini 응답이 비어 있습니다." : sb.toString();
    }

    /** Gemini는 user/model 두 가지 role만 허용. SYSTEM은 위에서 별도 처리되어 도달하지 않음. */
    private String toGeminiRole(MessageType type) {
        return type == MessageType.ASSISTANT ? "model" : "user";
    }
}