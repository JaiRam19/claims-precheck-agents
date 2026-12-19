package dev.jayram.spring_ai_graph_demo.config;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PdfDocConfig {

    @Bean
    public PDDocument pdDocument(){
        return new PDDocument();
    }
}
