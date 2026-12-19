package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.domain.Policy;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.MemberRepository;
import dev.jayram.spring_ai_graph_demo.repository.PolicyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Plain unit test: no Spring context and no database. Both repositories are mocked. */
class EligibilityAgentTest {

    private static final LocalDate SERVICE_DATE = LocalDate.of(2026, 3, 1);

    private MemberRepository memberRepo;
    private PolicyRepository policyRepo;
    private EligibilityAgent agent;

    @BeforeEach
    void setUp() {
        memberRepo = mock(MemberRepository.class);
        policyRepo = mock(PolicyRepository.class);
        agent = new EligibilityAgent(memberRepo, policyRepo);
    }

    private static ClaimRequest claim(String memberId, String policyNumber, LocalDate date) {
        return new ClaimRequest(memberId, policyNumber, "PRV-200", date, List.of("M25.561"),
                List.of(new ClaimRequest.Line("73721", 1, new BigDecimal("1100.00"))));
    }

    private static Policy policy(String number, String memberId, String status, boolean activeOnDate) {
        Policy policy = mock(Policy.class);
        when(policy.getPolicyNumber()).thenReturn(number);
        when(policy.getMemberId()).thenReturn(memberId);
        when(policy.getStatus()).thenReturn(status);
        when(policy.getStartDate()).thenReturn(LocalDate.of(2025, 1, 1));
        when(policy.getEndDate()).thenReturn(LocalDate.of(2025, 12, 31));
        when(policy.isActiveOn(any())).thenReturn(activeOnDate);
        return policy;
    }

    /** The Policy mock is built first (as an argument), so no stubbing is nested inside another. */
    private void givenPolicy(String policyNumber, Policy policy) {
        when(policyRepo.findById(policyNumber)).thenReturn(Optional.of(policy));
    }

    @Test
    void eligibleClaimPasses() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        givenPolicy("POL-5001", policy("POL-5001", "M1001", "ACTIVE", true));

        var finding = agent.check(claim("M1001", "POL-5001", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
        assertThat(finding.reasons()).isEmpty();
        assertThat(finding.riskPoints()).isZero();
    }

    @Test
    void unknownMemberFails() {
        when(memberRepo.existsById("M9999")).thenReturn(false);
        givenPolicy("POL-5001", policy("POL-5001", "M9999", "ACTIVE", true));

        var finding = agent.check(claim("M9999", "POL-5001", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly("Member M9999 not found");
    }

    @Test
    void unknownPolicyFailsWithoutException() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        when(policyRepo.findById("POL-0000")).thenReturn(Optional.empty());

        var finding = agent.check(claim("M1001", "POL-0000", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly("Policy POL-0000 not found");
    }

    @Test
    void policyOfAnotherMemberFails() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        givenPolicy("POL-5001", policy("POL-5001", "M2002", "ACTIVE", true));

        var finding = agent.check(claim("M1001", "POL-5001", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly("Policy POL-5001 does not belong to member M1001");
    }

    @Test
    void policyNotInForceOnServiceDateFails() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        givenPolicy("POL-5002", policy("POL-5002", "M1001", "ACTIVE", false));

        var finding = agent.check(claim("M1001", "POL-5002", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly(
                "Policy POL-5002 was not in force on 2026-03-01 (coverage 2025-01-01 to 2025-12-31)");
    }

    @Test
    void endedPolicyFails() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        givenPolicy("POL-5002", policy("POL-5002", "M1001", "ENDED", false));

        var finding = agent.check(claim("M1001", "POL-5002", SERVICE_DATE));

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).containsExactly("Policy POL-5002 is not active (status: ENDED)");
    }

    @Test
    void missingServiceDateSkipsDateRule() {
        when(memberRepo.existsById("M1001")).thenReturn(true);
        givenPolicy("POL-5001", policy("POL-5001", "M1001", "ACTIVE", true));

        var finding = agent.check(claim("M1001", "POL-5001", null));

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
    }
}
