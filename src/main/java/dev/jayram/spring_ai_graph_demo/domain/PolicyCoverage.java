package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

@Entity
public class PolicyCoverage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String policyNumber;
    private String cptCode;
    private boolean covered;
    private boolean priorAuthRequired;

    protected PolicyCoverage() {}

    public Long getId() { return id; }
    public String getPolicyNumber() { return policyNumber; }
    public String getCptCode() { return cptCode; }
    public boolean isCovered() { return covered; }
    public boolean isPriorAuthRequired() { return priorAuthRequired; }
}
