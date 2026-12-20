package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.domain.DecisionType;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class DecisionAgent {

    private final ChatClient chatClient;

    public DecisionAgent(ChatClient.Builder chatClient) {
        this.chatClient = chatClient.build();
    }


    private static final String SYSTEM_PROMPT = """
            You write the explanation for a claims pre-check decision for a human reviewer.
            You get the final decision, the total risk score, and the findings of each check.
            
            Rules:
            - Never change or question the decision. Explain it.
            - Use only the findings you are given. Do not invent facts, codes or sources.
            - Write 2 to 4 short sentences in plain English. Start with the decision.
            - Keep any source in brackets, such as [04_Prior_Authorization_Guide_2026.pdf, page 5], when a finding has one.
            - If there are no reasons, say the claim passed all checks.
            """;


    public DecisionResult decide(List<Finding> findings) {
        int totalRiskPoints = 0;
        int fails = 0;
        int warns = 0;
        int unchecked = 0;
        DecisionType decision;

        for (Finding finding : findings) {
            totalRiskPoints += finding.riskPoints();

            if (finding.status().equals(FindingStatus.FAIL)) {
                fails += 1;
            } else if (finding.status().equals(FindingStatus.WARN)) {
                warns += 1;
            }

            if (finding.status().equals(FindingStatus.WARN) && finding.riskPoints() == 0) {
                unchecked += 1;
            }
        }

        decision = decisionType(fails, unchecked, totalRiskPoints, warns);
        String userPrompt = buildFindingsText(decision, totalRiskPoints, findings);
        String summary;

        try {
            summary = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(userPrompt)
                    .call()
                    .content();
        } catch (Exception e) {
            summary = userPrompt;
            log.warn("DecisionAgent::decide - LLM call has failed due to {}", e.getMessage());
        }

        if (summary == null || summary.isBlank()) {
            summary = userPrompt;
        }

        return DecisionResult.builder()
                .decisionType(decision)
                .riskScore(totalRiskPoints)
                .summary(summary)
                .build();
    }

    private static @NonNull DecisionType decisionType(int fails, int unchecked, int totalRiskPoints, int warns) {
        DecisionType decision;
        if (fails > 0) {
            decision = DecisionType.REJECT;
        } else if (unchecked > 0) {
            decision = DecisionType.MANUAL_REVIEW;
        } else if (totalRiskPoints >= 60) {
            decision = DecisionType.MANUAL_REVIEW;
        } else if (totalRiskPoints >= 30 && warns >= 2) {
            decision = DecisionType.MANUAL_REVIEW;
        } else {
            decision = DecisionType.APPROVE;
        }
        return decision;
    }

    private String buildFindingsText(DecisionType decision, int riskScore, List<Finding> findings) {
        StringBuilder findingsText = new StringBuilder(" - Final decision, the total risk score, and the findings: ");

        findingsText
                .append(String.format("\n Decision: %s", decision))
                .append(String.format("\n Risk score: %s", riskScore))
                .append("\n");


        for (Finding finding : findings) {
            if (finding.reasons().isEmpty()) continue;
            findingsText.append(String.format("\n %s (%s, %s points)", finding.agent(), finding.status(), finding.riskPoints()));
            for (String reason : finding.reasons()) {
                findingsText.append("\n - ").append(reason);
            }
        }

        return findingsText.toString();
    }


}
