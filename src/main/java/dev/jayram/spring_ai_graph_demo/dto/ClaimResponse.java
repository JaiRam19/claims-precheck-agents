package dev.jayram.spring_ai_graph_demo.dto;

import dev.jayram.spring_ai_graph_demo.domain.Claim;
import dev.jayram.spring_ai_graph_demo.domain.ClaimStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record ClaimResponse(
        Long id,
        ClaimStatus status,
        String memberId,
        String policyNumber,
        String providerId,
        LocalDate serviceDate,
        List<String> diagnosisCodes,
        List<Line> lines,
        BigDecimal totalBilled,
        Instant submittedAt) {

    public record Line(String cptCode, int units, BigDecimal billedAmount) {}

    public static ClaimResponse from(Claim c) {
        return new ClaimResponse(
                c.getId(), c.getStatus(), c.getMemberId(), c.getPolicyNumber(), c.getProviderId(),
                c.getServiceDate(), List.copyOf(c.getDiagnosisCodes()),
                c.getLines().stream().map(l -> new Line(l.getCptCode(), l.getUnits(), l.getBilledAmount())).toList(),
                c.getTotalBilled(), c.getSubmittedAt());
    }
}
