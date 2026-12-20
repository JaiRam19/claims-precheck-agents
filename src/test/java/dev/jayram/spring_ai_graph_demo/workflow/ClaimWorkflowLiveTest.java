package dev.jayram.spring_ai_graph_demo.workflow;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.DecisionType;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
public class ClaimWorkflowLiveTest {

    @Autowired
    ClaimWorkflow workflow;

    @Test
    void goodClaimRunsThroughTheWholeGraph() {
        ClaimRequest claim = new ClaimRequest(
                "M1001", "POL-5001", "PRV-200",
                LocalDate.of(2026, 11, 5),
                java.util.List.of("J06.9"),
                java.util.List.of(new ClaimRequest.Line("99213", 1, new BigDecimal("90.00"))));

        ClaimOutcome outcome = workflow.run(claim);

        outcome.state().findings().forEach(System.out::println);
        System.out.println(outcome.decision());

        assertEquals(5, outcome.state().findings().size());
    }
    @Test
    void invalidClaimIsRejectedWithoutTheOtherChecks() {
        ClaimRequest claim = new ClaimRequest(
                "", "POL-5001", "PRV-200",
                LocalDate.of(2026, 11, 5),
                List.of("J06.9"),
                List.of(new ClaimRequest.Line("99213", 1, new BigDecimal("90.00"))));

        ClaimOutcome outcome = workflow.run(claim);

        assertEquals(1, outcome.state().findings().size());
        assertEquals(DecisionType.REJECT, outcome.decision().decisionType());
    }

    @Test
    void unknownMemberFailsEligibilityAndSkipsFraud() {
        ClaimRequest claim = new ClaimRequest(
                "M9999", "POL-5001", "PRV-200",
                LocalDate.of(2026, 11, 5),
                List.of("J06.9"),
                List.of(new ClaimRequest.Line("99213", 1, new BigDecimal("90.00"))));

        ClaimOutcome outcome = workflow.run(claim);

        outcome.state().findings().forEach(System.out::println);

        // Intake, Eligibility, Coding, Policy; Fraud is skipped
        assertEquals(4, outcome.state().findings().size());
        assertTrue(outcome.state().findings().stream()
                .noneMatch(f -> f.agent() == Agent.FRAUD));
        assertEquals(DecisionType.REJECT, outcome.decision().decisionType());
    }

}
