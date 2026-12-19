package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.LocalDate;

@Entity
public class Policy {
    @Id
    private String policyNumber;
    private String memberId;
    private String planName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;

    protected Policy() {}

    public String getPolicyNumber() { return policyNumber; }
    public String getMemberId() { return memberId; }
    public String getPlanName() { return planName; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public String getStatus() { return status; }

    public boolean isActiveOn(LocalDate date) {
        return "ACTIVE".equals(status) && !date.isBefore(startDate) && !date.isAfter(endDate);
    }
}
