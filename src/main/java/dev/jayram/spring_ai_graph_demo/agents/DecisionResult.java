package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.DecisionType;
import lombok.Builder;

@Builder
public record DecisionResult(DecisionType decisionType, int riskScore, String summary) {
}
