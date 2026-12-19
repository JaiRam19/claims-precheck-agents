package dev.jayram.spring_ai_graph_demo.rag;

import dev.jayram.spring_ai_graph_demo.dto.SearchResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class PolicySearchService {

    private final VectorStore vectorStore;

    public List<SearchResponse> search(String query, int topk){
        SearchRequest request = SearchRequest.builder()
                .query(query)
                .topK(topk)
                .build();

        List<Document> results = vectorStore.similaritySearch(request);
        List<SearchResponse> responses = new ArrayList<>();

        for(Document doc : results){
            SearchResponse response =  SearchResponse.builder()
                    .score(doc.getScore())
                    .contentType(doc.getMetadata().get("content_type").toString())
                    .sourceFile(doc.getMetadata().get("source_file").toString())
                    .docType(doc.getMetadata().get("doc_type").toString())
                    .pageNumber(Integer.valueOf(doc.getMetadata().get("page_number").toString()))
                    .text(doc.getText())
                    .build();
            responses.add(response);
        }
        return responses;
    }
}
