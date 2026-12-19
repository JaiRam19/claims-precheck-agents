package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.CptCodeRepository;
import dev.jayram.spring_ai_graph_demo.repository.Icd10CodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Plain unit test: no Spring context and no database. The code tables are mocked. */
class IntakeValidatorAgentTest {

    private static final Set<String> CPT_CODES = Set.of("73562", "73721", "99213", "27447");
    private static final Set<String> ICD10_CODES = Set.of("M25.561", "M17.11");

    private IntakeValidatorAgent agent;

    @BeforeEach
    void setUp() {
        CptCodeRepository cptRepository = mock(CptCodeRepository.class);
        Icd10CodeRepository icdRepository = mock(Icd10CodeRepository.class);
        when(cptRepository.existsById(anyString())).thenAnswer(i -> CPT_CODES.contains(i.<String>getArgument(0)));
        when(icdRepository.existsById(anyString())).thenAnswer(i -> ICD10_CODES.contains(i.<String>getArgument(0)));
        agent = new IntakeValidatorAgent(cptRepository, icdRepository);
    }

    private static ClaimRequest.Line line(String cpt, int units, String amount) {
        return new ClaimRequest.Line(cpt, units, amount == null ? null : new BigDecimal(amount));
    }

    private static ClaimRequest claim(LocalDate date, List<String> diagnoses, ClaimRequest.Line... lines) {
        return new ClaimRequest("M1001", "POL-5001", "PRV-200", date, diagnoses, List.of(lines));
    }

    private static ClaimRequest validClaim() {
        return claim(LocalDate.now().minusDays(10), List.of("M25.561"), line("73721", 1, "1100.00"));
    }

    @Test
    void validClaimPasses() {
        var finding = agent.validate(validClaim());

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
        assertThat(finding.reasons()).isEmpty();
        assertThat(finding.riskPoints()).isZero();
    }

    @Test
    void missingDiagnosisFails() {
        assertThat(agent.validate(claim(LocalDate.now(), List.of(), line("73721", 1, "10"))).reasons())
                .containsExactly("At least one ICD-10 diagnosis code is required");
        assertThat(agent.validate(claim(LocalDate.now(), null, line("73721", 1, "10"))).status())
                .isEqualTo(FindingStatus.FAIL);
    }

    @Test
    void unknownDiagnosisFails() {
        var finding = agent.validate(claim(LocalDate.now(), List.of("ZZZ.99"), line("73721", 1, "10")));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly("Diagnosis code ZZZ.99 is not a valid ICD-10 code");
    }

    @Test
    void diagnosisCodeIsNotCaseSensitive() {
        var finding = agent.validate(claim(LocalDate.now(), List.of("m17.11"), line("73721", 1, "10")));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
    }

    @Test
    void futureDateFails() {
        var finding = agent.validate(claim(LocalDate.now().plusDays(1), List.of("M25.561"), line("73721", 1, "10")));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons().get(0)).contains("is in the future");
    }

    @Test
    void todayAndOldestAllowedDatePass() {
        assertThat(agent.validate(claim(LocalDate.now(), List.of("M25.561"), line("73721", 1, "10"))).status())
                .isEqualTo(FindingStatus.PASS);
        assertThat(agent.validate(claim(LocalDate.now().minusDays(180), List.of("M25.561"), line("73721", 1, "10"))).status())
                .isEqualTo(FindingStatus.PASS);
    }

    @Test
    void olderThan180DaysFails() {
        var finding = agent.validate(claim(LocalDate.now().minusDays(181), List.of("M25.561"), line("73721", 1, "10")));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons().get(0)).contains("timely filing").contains("CO-29");
    }

    @Test
    void unknownProcedureCodeFails() {
        var finding = agent.validate(claim(LocalDate.now(), List.of("M25.561"), line("99999", 1, "10")));

        assertThat(finding.reasons()).containsExactly("Line 1: procedure code 99999 is not a valid CPT code");
    }

    @Test
    void zeroUnitsAndNegativeAmountFail() {
        var finding = agent.validate(claim(LocalDate.now(), List.of("M25.561"), line("73721", 0, "-5")));

        assertThat(finding.reasons()).containsExactly(
                "Line 1: units must be greater than zero",
                "Line 1: billed amount cannot be negative");
    }

    @Test
    void allProblemsAreReportedAtOnce() {
        var finding = agent.validate(claim(LocalDate.now().plusDays(2), List.of(),
                line("73721", 1, "10"), line("00000", 1, "10")));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).hasSize(3);
        assertThat(finding.reasons()).anyMatch(r -> r.startsWith("Line 2:"));
    }
}
