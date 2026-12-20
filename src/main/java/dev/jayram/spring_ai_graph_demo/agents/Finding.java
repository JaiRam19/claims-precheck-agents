package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import lombok.Builder;

import java.util.List;

@Builder
public record Finding(
        Agent agent,
        FindingStatus status,
        int riskPoints,
        List<String> reasons
) {

    public Finding {
        reasons = (reasons == null) ? List.of() : List.copyOf(reasons);
    }
}
