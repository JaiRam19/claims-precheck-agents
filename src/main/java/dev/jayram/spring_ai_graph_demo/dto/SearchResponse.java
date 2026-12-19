package dev.jayram.spring_ai_graph_demo.dto;

import lombok.Builder;

@Builder
public record SearchResponse(Double score, String contentType, String sourceFile, String docType, int pageNumber, String text) {
}
