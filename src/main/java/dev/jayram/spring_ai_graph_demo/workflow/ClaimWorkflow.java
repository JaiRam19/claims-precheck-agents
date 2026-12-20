package dev.jayram.spring_ai_graph_demo.workflow;

import dev.jayram.spring_ai_graph_demo.agents.*;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.agent.SelectionPolicy;
import org.springframework.ai.agent.graph.GraphAgent;
import org.springframework.ai.agent.graph.GraphAgentBuilder;
import org.springframework.ai.agent.graph.GraphWalker;
import org.springframework.ai.agent.graph.builtins.AgentNodes;
import org.springframework.ai.graph.Graph;
import org.springframework.ai.graph.Node;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ClaimWorkflow {

    private final IntakeValidatorAgent intakeValidatorAgent;
    private final EligibilityAgent eligibilityAgent;
    private final CodingAgent codingAgent;
    private final PolicyAgent policyAgent;
    private final FraudAgent fraudAgent;
    private final DecisionAgent decisionAgent;



    public ClaimOutcome run(ClaimRequest claim){
        GraphAgent<ClaimState, ClaimOutcome> agent = GraphAgent.builder(buildGraph()).build();
        return agent.result(ClaimState.of(claim)).output();
    }
    private Graph<ClaimState, ClaimOutcome> buildGraph(){
        Node<ClaimState, ClaimState> intake = intakeNode();
        Node<ClaimState, ClaimState> checks = checksNode();
        Node<ClaimState, ClaimState> fraud = fraudNode();
        Node<ClaimState, ClaimOutcome> decision = decisionNode();
        
        return Graph.builder()
                .inputType(ClaimState.class)
                .outputType(ClaimOutcome.class)
                .build(g -> {
                    g.edge(g.start, intake);
                    g.conditionalEdge(intake, decision, this::anyFailed);
                    g.edge(intake, checks);
                    g.conditionalEdge(checks, decision, this::anyFailed);
                    g.edge(checks, fraud);
                    g.edge(fraud, decision);
                    g.edge(decision, g.end);
                });
    }

    private boolean anyFailed(ClaimState state) {
        return state.findings().stream().anyMatch(finding -> finding.status().equals(FindingStatus.FAIL));
    }



    private Node<ClaimState, ClaimState> intakeNode(){
        return AgentNodes.builder("intake")
                .inputType(ClaimState.class)
                .outputType(ClaimState.class)
                .action((state, context) -> state.withFinding(intakeValidatorAgent.validate(state.claim())))
                .build();
    }

    private Node<ClaimState, ClaimState> eligibilityNode(){
        return AgentNodes.builder("eligibility")
                .inputType(ClaimState.class)
                .outputType(ClaimState.class)
                .action((state, context) -> state.withFinding(eligibilityAgent.check(state.claim())))
                .build();
    }

    private Node<ClaimState, ClaimState> codingNode(){
        return AgentNodes.builder("coding")
                .inputType(ClaimState.class)
                .outputType(ClaimState.class)
                .action((state, context) -> state.withFinding(codingAgent.check(state.claim())))
                .build();
    }

    private Node<ClaimState, ClaimState> policyNode(){
        return AgentNodes.builder("policy")
                .inputType(ClaimState.class)
                .outputType(ClaimState.class)
                .action((state, context) -> state.withFinding(policyAgent.check(state.claim())))
                .build();
    }

    private Node<ClaimState, ClaimState> checksNode(){
        return AgentNodes.parallel("checks",
                List.of(eligibilityNode(), codingNode(), policyNode()),
                SelectionPolicy.all(),
                this::merge,
                ParameterizedTypeReference.forType(ClaimState.class)
        );
    }

    private ClaimState merge(List<ClaimState> branches){
        List<Finding> findings = new ArrayList<>(branches.get(0).findings());
        branches.stream()
                .skip(1)
                .map(b -> b.findings().get(b.findings().size()-1))
                .forEach(findings::add);
        return new ClaimState(branches.get(0).claim(), findings);
    }

    private Node<ClaimState, ClaimState> fraudNode() {
        return AgentNodes.builder("fraud")
                .inputType(ClaimState.class)
                .outputType(ClaimState.class)
                .action((state, ctx) -> state.withFinding(fraudAgent.check(state.claim())))
                .build();
    }

    private Node<ClaimState, ClaimOutcome> decisionNode(){
        return AgentNodes.builder("decision")
                .inputType(ClaimState.class)
                .outputType(ClaimOutcome.class)
                .action((state, context) -> new ClaimOutcome(state, decisionAgent.decide(state.findings())))
                .build();
    }


}
