package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.CptCodeRepository;
import dev.jayram.spring_ai_graph_demo.repository.Icd10CodeRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Agent 1: checks that the claim is complete and well formed (plain code, no LLM).
 * It follows the "Claim data fields" table of the Billing and Claims Adjudication Rules.
 * Any problem makes the finding FAIL, and the reasons say exactly what is wrong.
 * It does not check eligibility, authorization or fraud, other agents do that.
 */
@Component
public class IntakeValidatorAgent {

    /** Timely filing limit: claims must be filed within 180 days of the date of service (CO-29). */
    private static final int TIMELY_FILING_DAYS = 180;

    private final CptCodeRepository cptCodeRepository;
    private final Icd10CodeRepository icd10CodeRepository;

    public IntakeValidatorAgent(CptCodeRepository cptCodeRepository, Icd10CodeRepository icd10CodeRepository) {
        this.cptCodeRepository = cptCodeRepository;
        this.icd10CodeRepository = icd10CodeRepository;
    }

    public Finding validate(ClaimRequest claim) {
        List<String> reasons = new ArrayList<>();

        checkIdentifiers(claim, reasons);
        checkServiceDate(claim, reasons);
        checkDiagnoses(claim, reasons);
        checkLines(claim, reasons);

        FindingStatus status = reasons.isEmpty() ? FindingStatus.PASS : FindingStatus.FAIL;

        return Finding.builder()
                .agent(Agent.INTAKE_VALIDATOR)
                .status(status)
                .riskPoints(0)
                .reasons(reasons)
                .build();
    }

    // rule 1: member, policy and provider are required
    private void checkIdentifiers(ClaimRequest claim, List<String> reasons) {
        if (isBlank(claim.memberId())) reasons.add("Member ID is required");
        if (isBlank(claim.policyNumber())) reasons.add("Policy number is required");
        if (isBlank(claim.providerId())) reasons.add("Provider ID is required");
    }

    // rule 2: date of service is required, not in the future, and within 180 days (timely filing)
    private void checkServiceDate(ClaimRequest claim, List<String> reasons) {
        LocalDate serviceDate = claim.serviceDate();
        if (Objects.isNull(serviceDate)) {
            reasons.add("Date of service is required");
            return;
        }
        LocalDate today = LocalDate.now();
        if (serviceDate.isAfter(today)) {
            reasons.add("Date of service " + serviceDate + " is in the future");
        } else if (ChronoUnit.DAYS.between(serviceDate, today) > TIMELY_FILING_DAYS) {
            reasons.add("Date of service " + serviceDate + " is more than " + TIMELY_FILING_DAYS
                    + " days ago (timely filing limit exceeded, CO-29)");
        }
    }

    // rule 3: at least one diagnosis code, and every code must be a valid ICD-10 code
    private void checkDiagnoses(ClaimRequest claim, List<String> reasons) {
        List<String> codes = claim.diagnosisCodes();
        if (Objects.isNull(codes) || codes.isEmpty()) {
            reasons.add("At least one ICD-10 diagnosis code is required");
            return;
        }
        for (String code : codes) {
            if (isBlank(code)) {
                reasons.add("Diagnosis code is blank");
            } else if (!icd10CodeRepository.existsById(code.trim().toUpperCase())) {
                reasons.add("Diagnosis code " + code.trim() + " is not a valid ICD-10 code");
            }
        }
    }

    // rule 4: at least one line; each line needs a valid CPT code, positive units and a billed amount >= 0
    private void checkLines(ClaimRequest claim, List<String> reasons) {
        List<ClaimRequest.Line> lines = claim.lines();
        if (Objects.isNull(lines) || lines.isEmpty()) {
            reasons.add("At least one claim line is required");
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            ClaimRequest.Line line = lines.get(i);
            String where = "Line " + (i + 1) + ": ";

            if (isBlank(line.cptCode())) {
                reasons.add(where + "procedure code (CPT) is required");
            } else if (!cptCodeRepository.existsById(line.cptCode().trim())) {
                reasons.add(where + "procedure code " + line.cptCode().trim() + " is not a valid CPT code");
            }
            if (line.units() <= 0) {
                reasons.add(where + "units must be greater than zero");
            }
            if (Objects.isNull(line.billedAmount())) {
                reasons.add(where + "billed amount is required");
            } else if (line.billedAmount().compareTo(BigDecimal.ZERO) < 0) {
                reasons.add(where + "billed amount cannot be negative");
            }
        }
    }

    private static boolean isBlank(String value) {
        return Objects.isNull(value) || value.isBlank();
    }
}
