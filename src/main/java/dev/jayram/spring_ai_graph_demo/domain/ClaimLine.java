package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;

@Entity
public class ClaimLine {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "claim_id")
    private Claim claim;

    private String cptCode;
    private int units;
    private BigDecimal billedAmount;

    protected ClaimLine() {}

    public ClaimLine(String cptCode, int units, BigDecimal billedAmount) {
        this.cptCode = cptCode;
        this.units = units;
        this.billedAmount = billedAmount;
    }

    void setClaim(Claim claim) { this.claim = claim; }

    public Long getId() { return id; }
    public String getCptCode() { return cptCode; }
    public int getUnits() { return units; }
    public BigDecimal getBilledAmount() { return billedAmount; }
}
