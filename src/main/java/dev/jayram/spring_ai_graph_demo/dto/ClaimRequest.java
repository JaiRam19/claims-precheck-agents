package dev.jayram.spring_ai_graph_demo.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Incoming claim. Diagnosis codes may be empty on purpose: a claim with no diagnosis
 * is accepted here and rejected by the Intake Validator agent with a reason.
 */
public record ClaimRequest(
        @NotBlank String memberId,
        @NotBlank String policyNumber,
        @NotBlank String providerId,
        @NotNull LocalDate serviceDate,
        List<String> diagnosisCodes,
        @NotEmpty @Valid List<Line> lines) {

    public record Line(
            @NotBlank String cptCode,
            @Positive int units,
            @NotNull @PositiveOrZero BigDecimal billedAmount) {}
}
