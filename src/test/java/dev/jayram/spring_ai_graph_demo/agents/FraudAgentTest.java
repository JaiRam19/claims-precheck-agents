package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.Claim;
import dev.jayram.spring_ai_graph_demo.domain.CptCode;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.domain.ProviderHistory;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.ClaimRepository;
import dev.jayram.spring_ai_graph_demo.repository.CptCodeRepository;
import dev.jayram.spring_ai_graph_demo.repository.ProviderHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Plain unit test: no Spring context and no database. The three repositories are mocked.
 * Points follow the risk table of the fraud policy: billed above 200% of standard 20,
 * denial rate above 25% 20, above 40% 35 (only the higher one), provider average billed above 200% 20.
 * Mocks are built before they are passed to another stubbing call, so no stubbing is nested.
 */
class FraudAgentTest {

    private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 12, 1);

    private ClaimRepository claimRepo;
    private ProviderHistoryRepository historyRepo;
    private CptCodeRepository cptRepo;
    private FraudAgent agent;

    @BeforeEach
    void setUp() {
        claimRepo = mock(ClaimRepository.class);
        historyRepo = mock(ProviderHistoryRepository.class);
        cptRepo = mock(CptCodeRepository.class);
        agent = new FraudAgent(historyRepo, claimRepo, cptRepo);
    }

    private static ClaimRequest claim(LocalDate date, String cpt, int units, String billed) {
        return new ClaimRequest("M1001", "POL-5001", "PRV-300", date, List.of("M25.561"),
                List.of(new ClaimRequest.Line(cpt, units, new BigDecimal(billed))));
    }

    private void givenCpt(String code, String standardAmount) {
        CptCode cpt = mock(CptCode.class);
        when(cpt.getStandardAmount()).thenReturn(new BigDecimal(standardAmount));
        when(cptRepo.findById(code)).thenReturn(Optional.of(cpt));
    }

    /** denialRate is a fraction, for example 0.5 for 50%. */
    private void givenHistory(double denialRate, String avgBilled) {
        ProviderHistory history = mock(ProviderHistory.class);
        when(history.getProviderId()).thenReturn("PRV-300");
        when(history.denialRate()).thenReturn(denialRate);
        when(history.getAvgBilledAmount()).thenReturn(new BigDecimal(avgBilled));
        when(historyRepo.findById("PRV-300")).thenReturn(Optional.of(history));
    }

    @Test
    void cleanClaimPasses() {
        givenCpt("73721", "400.00");
        givenHistory(0.05, "110.00");

        var finding = agent.check(claim(SERVICE_DATE, "73721", 1, "400.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
        assertThat(finding.riskPoints()).isZero();
        assertThat(finding.reasons()).isEmpty();
    }

    @Test
    void duplicateClaimFails() {
        givenCpt("73721", "400.00");
        givenHistory(0.05, "110.00");
        Claim earlier = mock(Claim.class);
        when(earlier.getId()).thenReturn(1001L);
        when(claimRepo.findByMemberIdAndProviderIdAndServiceDate("M1001", "PRV-300", SERVICE_DATE))
                .thenReturn(List.of(earlier));

        var finding = agent.check(claim(SERVICE_DATE, "73721", 1, "400.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).anyMatch(r -> r.contains("Possible duplicate of claim 1001"));
    }

    @Test
    void missingServiceDateSkipsDuplicateCheck() {
        givenCpt("73721", "400.00");
        givenHistory(0.05, "110.00");

        var finding = agent.check(claim(null, "73721", 1, "400.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
        verify(claimRepo, never()).findByMemberIdAndProviderIdAndServiceDate(any(), any(), any());
    }

    @Test
    void billedAboveTwiceStandardAddsTwentyPoints() {
        givenCpt("73562", "120.00");
        givenHistory(0.05, "110.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "300.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.riskPoints()).isEqualTo(20);
        assertThat(finding.reasons()).hasSize(1);
        assertThat(finding.reasons().get(0)).contains("73562").contains("above 200%");
    }

    @Test
    void billedExactlyTwiceStandardIsNotFlagged() {
        givenCpt("73562", "120.00");
        givenHistory(0.05, "110.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "240.00"));

        assertThat(finding.riskPoints()).isZero();
    }

    @Test
    void billedAmountIsComparedPerUnit() {
        givenCpt("73562", "120.00");
        givenHistory(0.05, "110.00");

        // 3 units at 100.00 each: 300.00 in total, but below 240.00 per unit
        var finding = agent.check(claim(SERVICE_DATE, "73562", 3, "300.00"));

        assertThat(finding.riskPoints()).isZero();
    }

    @Test
    void denialRateAboveFortyPercentAddsThirtyFive() {
        givenCpt("73562", "120.00");
        givenHistory(0.50, "100.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "120.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.riskPoints()).isEqualTo(35);
        assertThat(finding.reasons()).hasSize(1);
        assertThat(finding.reasons().get(0)).contains("denial rate").contains("above 40%");
    }

    @Test
    void denialRateBetweenTwentyFiveAndFortyAddsTwenty() {
        givenCpt("73562", "120.00");
        givenHistory(0.30, "100.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "120.00"));

        assertThat(finding.riskPoints()).isEqualTo(20);
        assertThat(finding.reasons().get(0)).contains("above 25%");
    }

    @Test
    void denialRateOnTheBoundariesAddsNothingExtra() {
        givenCpt("73562", "120.00");

        givenHistory(0.25, "100.00");
        assertThat(agent.check(claim(SERVICE_DATE, "73562", 1, "120.00")).riskPoints()).isZero();

        givenHistory(0.40, "100.00");
        assertThat(agent.check(claim(SERVICE_DATE, "73562", 1, "120.00")).riskPoints()).isEqualTo(20);
    }

    @Test
    void providerAverageAboveTwiceStandardAddsTwenty() {
        givenCpt("73562", "120.00");
        givenHistory(0.05, "450.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "120.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.riskPoints()).isEqualTo(20);
    }

    @Test
    void highRiskProviderGetsAllSignals() {
        givenCpt("73562", "120.00");
        givenHistory(0.50, "450.00");

        // 3 units at 450.00 each: billed 20 + denial rate 35 + provider average 20
        var finding = agent.check(claim(SERVICE_DATE, "73562", 3, "1350.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.riskPoints()).isEqualTo(75);
        assertThat(finding.reasons()).hasSize(3);
    }

    @Test
    void duplicateKeepsTheOtherPoints() {
        givenCpt("73562", "120.00");
        givenHistory(0.50, "100.00");
        Claim earlier = mock(Claim.class);
        when(earlier.getId()).thenReturn(1001L);
        when(claimRepo.findByMemberIdAndProviderIdAndServiceDate("M1001", "PRV-300", SERVICE_DATE))
                .thenReturn(List.of(earlier));

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "120.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.riskPoints()).isEqualTo(35);
    }

    @Test
    void providerWithoutHistoryAddsNoProviderPoints() {
        givenCpt("73562", "120.00");

        var finding = agent.check(claim(SERVICE_DATE, "73562", 1, "120.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
        assertThat(finding.riskPoints()).isZero();
    }

    @Test
    void unknownProcedureCodeIsSkippedWithoutException() {
        givenHistory(0.05, "110.00");

        var finding = agent.check(claim(SERVICE_DATE, "99999", 1, "9999.00"));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
    }
}
