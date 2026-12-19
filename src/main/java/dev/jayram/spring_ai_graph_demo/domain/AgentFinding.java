package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class AgentFinding {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long claimId;
    private String agentName;

    @Enumerated(EnumType.STRING)
    private FindingStatus status;

    private int riskPoints;
    private String reasons;
    private Instant createdAt;

    protected AgentFinding() {}

    public AgentFinding(Long claimId, String agentName, FindingStatus status, int riskPoints, String reasons) {
        this.claimId = claimId;
        this.agentName = agentName;
        this.status = status;
        this.riskPoints = riskPoints;
        this.reasons = reasons;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public String getAgentName() { return agentName; }
    public FindingStatus getStatus() { return status; }
    public int getRiskPoints() { return riskPoints; }
    public String getReasons() { return reasons; }
    public Instant getCreatedAt() { return createdAt; }
}
