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
 * Live test: calls the real OpenAI model and the real database (docker compose must be up).
 * It is skipped when OPENAI_API_KEY is not set. Answers from an LLM can vary, so if one fails,
 * read the printed finding before deciding whether the code or the prompt needs a change.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class CodingAgentLiveTest {

    @Autowired
    private CodingAgent codingAgent;

    private static ClaimRequest claim(String diagnosis, String cpt) {
        return new ClaimRequest("M1001", "POL-5001", "PRV-200", LocalDate.now().minusDays(5),
                List.of(diagnosis),
                List.of(new ClaimRequest.Line(cpt, 1, new BigDecimal("1100.00"))));
    }

    @Test
    void kneeMriForKneePainIsConsistent() {
        Finding finding = codingAgent.check(claim("M25.561", "73721"));
        System.out.println("KNEE MRI + KNEE PAIN -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.PASS);
    }

    @Test
    void kneeMriForColdIsFlagged() {
        Finding finding = codingAgent.check(claim("J06.9", "73721"));
        System.out.println("KNEE MRI + COLD -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
        assertThat(finding.reasons()).isNotEmpty();
        assertThat(finding.riskPoints()).isPositive();
    }

    @Test
    void kneeReplacementForColdIsFlagged() {
        Finding finding = codingAgent.check(claim("J06.9", "27447"));
        System.out.println("KNEE REPLACEMENT + COLD -> " + finding);

        assertThat(finding.status()).isEqualTo(FindingStatus.WARN);
    }
}
