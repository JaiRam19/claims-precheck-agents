package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.math.BigDecimal;

@Entity
public class ProviderHistory {
    @Id
    private String providerId;
    private int totalClaims;
    private int deniedClaims;
    private BigDecimal avgBilledAmount;

    protected ProviderHistory() {}

    public String getProviderId() { return providerId; }
    public int getTotalClaims() { return totalClaims; }
    public int getDeniedClaims() { return deniedClaims; }
    public BigDecimal getAvgBilledAmount() { return avgBilledAmount; }

    public double denialRate() {
        return totalClaims == 0 ? 0 : (double) deniedClaims / totalClaims;
    }
}
