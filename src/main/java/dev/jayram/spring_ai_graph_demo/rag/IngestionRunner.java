package dev.jayram.spring_ai_graph_demo.rag;


import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class IngestionRunner implements ApplicationRunner {

    private final PolicyIngestionService service;

    @Value("${app.ingestion.enabled:false}")
    private boolean enabled;

    @Override
    public void run(ApplicationArguments args){
        if(enabled) service.ingestAll();
    }
}
