package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
public class Claim {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String memberId;
    private String policyNumber;
    private String providerId;
    private LocalDate serviceDate;

    @Enumerated(EnumType.STRING)
    private ClaimStatus status;

    private BigDecimal totalBilled;
    private Instant submittedAt;

    @ElementCollection
    @CollectionTable(name = "claim_diagnosis", joinColumns = @JoinColumn(name = "claim_id"))
    @Column(name = "icd10_code")
    private List<String> diagnosisCodes = new ArrayList<>();

    @OneToMany(mappedBy = "claim", cascade = jakarta.persistence.CascadeType.ALL, orphanRemoval = true)
    private List<ClaimLine> lines = new ArrayList<>();

    protected Claim() {}

    public Claim(String memberId, String policyNumber, String providerId, LocalDate serviceDate) {
        this.memberId = memberId;
        this.policyNumber = policyNumber;
        this.providerId = providerId;
        this.serviceDate = serviceDate;
        this.status = ClaimStatus.SUBMITTED;
        this.submittedAt = Instant.now();
        this.totalBilled = BigDecimal.ZERO;
    }

    public void addLine(ClaimLine line) {
        line.setClaim(this);
        lines.add(line);
        totalBilled = totalBilled.add(line.getBilledAmount());
    }

    public void setStatus(ClaimStatus status) { this.status = status; }

    public Long getId() { return id; }
    public String getMemberId() { return memberId; }
    public String getPolicyNumber() { return policyNumber; }
    public String getProviderId() { return providerId; }
    public LocalDate getServiceDate() { return serviceDate; }
    public ClaimStatus getStatus() { return status; }
    public BigDecimal getTotalBilled() { return totalBilled; }
    public Instant getSubmittedAt() { return submittedAt; }
    public List<String> getDiagnosisCodes() { return diagnosisCodes; }
    public List<ClaimLine> getLines() { return lines; }
}
