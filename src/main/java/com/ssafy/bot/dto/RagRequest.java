package com.ssafy.bot.dto;
import com.fasterxml.jackson.annotation.JsonProperty;

public record RagRequest(String query, @JsonProperty("n_results") int nResults) {}
