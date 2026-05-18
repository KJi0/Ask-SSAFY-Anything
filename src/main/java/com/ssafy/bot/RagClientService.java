package com.ssafy.bot;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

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
/*
    public String ask(String question) {
        if (question == null || question.isBlank()) {
            return "";
        }

        try {
            RagResponse response = client.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/integrated-chat")
                            .queryParam("n_results", resultsCount)
                            .queryParam("message", question)
                            .build())
                    .retrieve()
                    .body(RagResponse.class);
*/
    public String ask(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }
        System.out.println("[DEBUG] history size: " + history.size());
        System.out.println("[DEBUG] requestBody: " + new RagRequest(history));
        
//        try {
//            RagRequest requestBody = new RagRequest(history);
// 
//            RagResponse response = client.post()
//                    .uri(uriBuilder -> uriBuilder
//                            .path("/integrated-chat")
//                            .queryParam("n_results", resultsCount)
//                            .build())
//                    .contentType(MediaType.APPLICATION_JSON)
//                    .body(requestBody)
//                    .retrieve()
//                    .body(RagResponse.class);
        try {
            // RagRequest requestBody = new RagRequest(history);
            var requestBody = new java.util.HashMap<String, Object>();
            requestBody.put("history", history);
            
            RagResponse response = client.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/integrated-chat")
                            .queryParam("n_results", resultsCount)
                            .build())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .onStatus(status -> true, (req, res) -> {
                        System.out.println("[DEBUG] HTTP method: " + req.getMethod());
                        System.out.println("[DEBUG] status: " + res.getStatusCode());
                    })
                    .body(RagResponse.class);
            if (response == null || response.answer() == null || response.answer().isBlank()) {
                return "RAG server response is empty.";
            }
            if (response.source() == null || response.source().isBlank()) {
                return response.answer();
            }
            return response.answer() + "\n\nSource: " + response.source();
        } catch (RestClientResponseException e) {
            return "RAG server call failed. Status: " + e.getStatusCode() + ", body: " + e.getResponseBodyAsString();
        } catch (Exception e) {
            return "RAG server call failed. Please check that chatbot_mvp/servers is running on the configured port.";
        }
    }
    private record RagRequest(List<ChatMessage> history) {}
    private record RagResponse(String answer, String source) {
    }
}
