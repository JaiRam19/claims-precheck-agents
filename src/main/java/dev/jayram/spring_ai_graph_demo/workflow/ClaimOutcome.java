package dev.jayram.spring_ai_graph_demo.workflow;

import dev.jayram.spring_ai_graph_demo.agents.DecisionResult;

public record ClaimOutcome(ClaimState state, DecisionResult decision) {
}
