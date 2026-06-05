package com.ssafy.bot.service;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.bot.dto.ChatMessage;
import com.ssafy.bot.dto.RagResult;

@Service
public class RagClientService {

    private final RestClient client;
    private final int resultsCount;

    public RagClientService(
            @Value("${app.rag.base-url}") String baseUrl,
            @Value("${app.rag.n-results}") int resultsCount
    ) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(new SimpleClientHttpRequestFactory())
                .build();
        this.resultsCount = resultsCount;
    }

    public RagResult ask(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return new RagResult("", null, List.of());
        }

        try {
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("history", history);

            RagResult response = client.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/integrated-chat")
                            .queryParam("n_results", resultsCount)
                            .build())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(RagResult.class);

            if (response == null || response.answer() == null || response.answer().isBlank()) {
                return new RagResult("RAG server response is empty.", null, List.of());
            }
            return new RagResult(
                    response.answer(),
                    response.source(),
                    response.references() != null ? response.references() : List.of()
            );
        } catch (RestClientResponseException e) {
            return new RagResult(
                    "RAG server call failed. Status: " + e.getStatusCode() + ", body: " + e.getResponseBodyAsString(),
                    null, List.of());
        } catch (Exception e) {
            return new RagResult(
                    "RAG server call failed. Please check that chatbot_mvp/servers is running on the configured port.",
                    null, List.of());
        }
    }
}
