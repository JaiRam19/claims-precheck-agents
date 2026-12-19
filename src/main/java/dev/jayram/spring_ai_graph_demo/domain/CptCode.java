package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;

@Entity
public class CptCode {
    @Id
    private String code;
    private String description;
    private BigDecimal standardAmount;

    protected CptCode() {}

    public String getCode() { return code; }
    public String getDescription() { return description; }
    public BigDecimal getStandardAmount() { return standardAmount; }
}
