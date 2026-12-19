package dev.jayram.spring_ai_graph_demo.web;

import dev.jayram.spring_ai_graph_demo.dto.SearchResponse;
import dev.jayram.spring_ai_graph_demo.rag.PolicySearchService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.document.Document;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/policies")
@RequiredArgsConstructor
public class PolicySearchController {

    private final PolicySearchService service;

    @GetMapping("/search")
    public ResponseEntity<List<SearchResponse>> searchEmbeddings(@RequestParam String query, @RequestParam int topK){
        return ResponseEntity.ok(service.search(query, topK));
    }
}
