package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Icd10Code {
    @Id
    private String code;
    private String description;

    protected Icd10Code() {}

    public String getCode() { return code; }
    public String getDescription() { return description; }
}
