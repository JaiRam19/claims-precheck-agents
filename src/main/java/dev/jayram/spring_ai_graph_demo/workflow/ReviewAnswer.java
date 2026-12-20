package dev.jayram.spring_ai_graph_demo.workflow;

import com.openai.models.decisions.Decision;
import dev.jayram.spring_ai_graph_demo.agents.DecisionResult;
import dev.jayram.spring_ai_graph_demo.domain.DecisionType;
import lombok.Builder;

@Builder
public record ReviewAnswer(boolean approved, String reviewer, String notes) {

    public ClaimOutcome applyTo(ClaimOutcome outcome){
        DecisionResult before = outcome.decision();
        DecisionResult after = DecisionResult.builder()
                .decisionType(approved() ? DecisionType.APPROVE : DecisionType.REJECT)
                .riskScore(before.riskScore())
                .summary(String.format("%s \n\n Human Review by %s \n note: %s", before.summary(), reviewer(), notes()))
                .build();
        return new ClaimOutcome(outcome.state(), after);
    }
}
