package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import java.time.Instant;

@Entity
public class ClaimDecision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long claimId;

    @Enumerated(EnumType.STRING)
    private DecisionType decision;

    private int riskScore;
    private String summary;
    private String decidedBy;
    private Instant decidedAt;

    protected ClaimDecision() {}

    public ClaimDecision(Long claimId, DecisionType decision, int riskScore, String summary, String decidedBy) {
        this.claimId = claimId;
        this.decision = decision;
        this.riskScore = riskScore;
        this.summary = summary;
        this.decidedBy = decidedBy;
        this.decidedAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public DecisionType getDecision() { return decision; }
    public int getRiskScore() { return riskScore; }
    public String getSummary() { return summary; }
    public String getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
}
