package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Live test: real OpenAI model, real database and the ingested policy documents in vector_store
 * (docker compose must be up and the ingestion must have run once).
 * It is skipped when OPENAI_API_KEY is not set. LLM answers can vary, so read the printed finding
 * before deciding whether the code or the prompt needs a change.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class PolicyAgentLiveTest {

    @Autowired
    private PolicyAgent policyAgent;

    private static ClaimRequest claim(String cpt) {
        return new ClaimRequest("M1001", "POL-5001", "PRV-200", LocalDate.now().minusDays(5),
                List.of("M25.561"),
                List.of(new ClaimRequest.Line(cpt, 1, new BigDecimal("1100.00"))));
    }

    @Test
    void kneeMriNeedsPriorAuthorization() {
        Finding finding = policyAgent.check(claim("73721"));
        System.out.println("KNEE MRI 73721 -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.riskPoints()).isPositive();
        assertThat(finding.reasons()).isNotEmpty();
    }

    @Test
    void kneeReplacementIsExcluded() {
        Finding finding = policyAgent.check(claim("27447"));
        System.out.println("KNEE REPLACEMENT 27447 -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.FAIL);
        assertThat(finding.reasons()).isNotEmpty();
    }

    @Test
    void officeVisitIsClean() {
        Finding finding = policyAgent.check(claim("99213"));
        System.out.println("OFFICE VISIT 99213 -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
    }
}
