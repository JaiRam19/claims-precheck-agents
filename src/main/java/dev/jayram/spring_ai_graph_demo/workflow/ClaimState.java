package dev.jayram.spring_ai_graph_demo.workflow;

import dev.jayram.spring_ai_graph_demo.agents.Finding;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;

import java.util.ArrayList;
import java.util.List;

public record ClaimState(ClaimRequest claim, List<Finding> findings) {

    public ClaimState withFinding(Finding finding) {
        List<Finding> copy = new ArrayList<>(findings);
        copy.add(finding);
        return new ClaimState(claim, copy);
    }

    public static ClaimState of(ClaimRequest claim){
        return new ClaimState(claim, List.of());
    }
}
