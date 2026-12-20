package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.DecisionType;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Plain unit test: no Spring context and no real LLM. The ChatClient is mocked, so the decision
 * rules are tested on their own. Rules: any FAIL rejects; a WARN with 0 points (a check that did
 * not run) or a score of 60 and above goes to manual review; a score of 30 to 59 with two or more
 * warnings goes to manual review; everything else is approved.
 */
class DecisionAgentTest {

    private static Finding finding(Agent agent, FindingStatus status, int points, String... reasons) {
        return Finding.builder().agent(agent).status(status).riskPoints(points).reasons(List.of(reasons)).build();
    }

    private static DecisionAgent agentReturning(String summary) {
        ChatClient chatClient = mock(ChatClient.class, RETURNS_DEEP_STUBS);
        when(chatClient.prompt().system(anyString()).user(anyString()).call().content()).thenReturn(summary);
        return agentWith(chatClient);
    }

    private static DecisionAgent agentThrowing() {
        ChatClient chatClient = mock(ChatClient.class);
        when(chatClient.prompt()).thenThrow(new RuntimeException("boom"));
        return agentWith(chatClient);
    }

    private static DecisionAgent agentWith(ChatClient chatClient) {
        ChatClient.Builder builder = mock(ChatClient.Builder.class);
        when(builder.build()).thenReturn(chatClient);
        return new DecisionAgent(builder);
    }

    private static final Finding PASS_INTAKE = finding(Agent.INTAKE_VALIDATOR, FindingStatus.PASS, 0);

    @Test
    void allChecksPassedApproves() {
        var result = agentReturning("ok").decide(List.of(
                PASS_INTAKE, finding(Agent.ELIGIBILITY, FindingStatus.PASS, 0)));

        assertThat(result.decisionType()).isEqualTo(DecisionType.APPROVE);
        assertThat(result.riskScore()).isZero();
        assertThat(result.summary()).isEqualTo("ok");
    }

    @Test
    void anyFailRejectsEvenWithLowScore() {
        var result = agentReturning("ok").decide(List.of(
                PASS_INTAKE, finding(Agent.ELIGIBILITY, FindingStatus.FAIL, 0, "Policy POL-5002 is not active")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.REJECT);
    }

    @Test
    void failBeatsHighScore() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.FRAUD, FindingStatus.FAIL, 75, "Possible duplicate")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.REJECT);
        assertThat(result.riskScore()).isEqualTo(75);
    }

    @Test
    void warnWithZeroPointsMeansUncheckedAndGoesToManualReview() {
        var result = agentReturning("ok").decide(List.of(
                PASS_INTAKE, finding(Agent.CODING, FindingStatus.WARN, 0, "Coding review unavailable")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.MANUAL_REVIEW);
    }

    @Test
    void scoreBelowThirtyApproves() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.FRAUD, FindingStatus.WARN, 20, "Billed above 200%")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.APPROVE);
        assertThat(result.riskScore()).isEqualTo(20);
    }

    @Test
    void singleWarningBetweenThirtyAndFiftyNineApproves() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.POLICY, FindingStatus.WARN, 30, "Requires prior authorization")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.APPROVE);
    }

    @Test
    void twoWarningsWithScoreAtLeastThirtyGoToManualReview() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.POLICY, FindingStatus.WARN, 30, "Requires prior authorization"),
                finding(Agent.FRAUD, FindingStatus.WARN, 25, "Denial rate above 25%")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.MANUAL_REVIEW);
        assertThat(result.riskScore()).isEqualTo(55);
    }

    @Test
    void twoWarningsBelowThirtyStillApprove() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.CODING, FindingStatus.WARN, 10, "a"),
                finding(Agent.FRAUD, FindingStatus.WARN, 10, "b")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.APPROVE);
    }

    @Test
    void scoreOfSixtyOrMoreGoesToManualReview() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.FRAUD, FindingStatus.WARN, 60, "many signals")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.MANUAL_REVIEW);
    }

    @Test
    void scoreOfFiftyNineWithOneWarningApproves() {
        var result = agentReturning("ok").decide(List.of(
                finding(Agent.FRAUD, FindingStatus.WARN, 59, "many signals")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.APPROVE);
    }

    @Test
    void whenTheLlmFailsTheDecisionStillComesOutWithAFallbackSummary() {
        var result = agentThrowing().decide(List.of(
                finding(Agent.POLICY, FindingStatus.WARN, 30, "CPT 73721: Requires prior authorization"),
                finding(Agent.FRAUD, FindingStatus.WARN, 25, "Provider PRV-300 denial rate is 50.0%")));

        assertThat(result.decisionType()).isEqualTo(DecisionType.MANUAL_REVIEW);
        assertThat(result.summary()).contains("MANUAL_REVIEW", "55")
                .contains("CPT 73721: Requires prior authorization")
                .contains("Provider PRV-300 denial rate is 50.0%");
    }

    @Test
    void aBlankLlmAnswerUsesTheFallbackSummary() {
        var result = agentReturning("   ").decide(List.of(
                finding(Agent.POLICY, FindingStatus.WARN, 30, "CPT 73721: Requires prior authorization")));

        assertThat(result.summary()).isNotBlank().contains("CPT 73721: Requires prior authorization");
    }
}
