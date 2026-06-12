package com.ssafy.bot.service;

import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import com.ssafy.bot.dto.RagReference;
import com.ssafy.bot.dto.RagRequest;
import com.ssafy.bot.dto.RetrieveResponse;

import lombok.extern.slf4j.Slf4j;

/**
 * Python 벡터 검색 서버의 /retrieve 엔드포인트를 호출한다.
 * Python 서버는 ChromaDB 검색만 수행하며, LLM 호출은 하지 않는다.
 */
@Slf4j
@Service
public class RagRetrievalService {
	
	private final RestClient restClient;
	
    public RagRetrievalService(RestClient customRestClient) {
        this.restClient = customRestClient;
    }

    /**
     * 쿼리와 가장 유사한 벡터 후보 목록을 반환한다.
     * 서버 연결 실패 시 예외를 던지지 않고 빈 리스트를 반환한다.
     */
    public List<RagReference> retrieve(String query, int nResults) {
        try {
            RetrieveResponse response = restClient.post()
                    .uri("/retrieve")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new RagRequest(query, nResults))
                    .retrieve()
                    .body(RetrieveResponse.class);

            return (response != null && response.candidates() != null)
                    ? response.candidates()
                    : List.of();
        } catch (Exception e) {
            log.error("벡터 검색 서버 호출 실패: {}", e.getMessage());
            return List.of();
        }
    }
}