package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.dto.SearchResponse;
import dev.jayram.spring_ai_graph_demo.rag.PolicySearchService;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Component
public class PolicyAgent {


    private final PolicySearchService policySearchService;
    private final ChatClient chatClient;

    public PolicyAgent(PolicySearchService policySearchService, ChatClient.Builder chatClient) {
        this.policySearchService = policySearchService;
        this.chatClient = chatClient.build();
    }

    private static final String SYSTEM_PROMPT = """
            You are a claims policy reviewer for a US health insurer.
            You get one procedure (CPT code) from a claim, the member's policy number, and excerpts
            from the insurer's policy documents. Each excerpt starts with [file, page].
            No prior authorization number was submitted with the claim.
            
            Rules:
            - Use only the excerpts. If they do not say, answer false and do not guess.
            - excluded = true only when the excerpts say this service is not covered or is excluded
              under this policy.
            - priorAuthRequired = true only when the excerpts say this procedure needs prior authorization.
            - reasons: one short sentence per finding, ending with the source in brackets,
              for example "Requires prior authorization [04_Prior_Authorization_Guide_2026.pdf, page 5]".
            - If neither applies, return an empty reasons list.
            """;

    public Finding check(ClaimRequest claim) {

        List<String> reasons = new ArrayList<>();
        boolean excluded = false;
        boolean priorAuth = false;
        FindingStatus status = FindingStatus.PASS;
        int riskPoints = 0;
        boolean unavailable;


        for (ClaimRequest.Line line : claim.lines()) {

            LineResult lineResult = null;

            try{
                 unavailable = false;
                 lineResult = checkLine(claim, line);
            } catch (Exception e) {
                log.warn("Policy Agent Failed due to ", e.getMessage());
                unavailable = true;
            }

            if (Objects.nonNull(lineResult)) {

                if (lineResult.excluded()) excluded = true;
                if (lineResult.priorAuthRequired()) priorAuth = true;

                lineResult.reasons().ifPresent(reason -> {
                    reasons.add(String.format("CPT %s : %s", line.cptCode(), reason));
                });

                if (excluded) {
                    status = FindingStatus.FAIL;
                    riskPoints = 0;
                } else if (unavailable) {
                    status = FindingStatus.WARN;
                    riskPoints = 0;
                    reasons.add(String.format("CPT %s : policy review unavailable", line.cptCode()));
                } else if (priorAuth) {
                    status = FindingStatus.WARN;
                    riskPoints = 30;
                }else {
                    status = FindingStatus.PASS;
                    riskPoints = 0;
                }
            }
        }


        return Finding.builder()
                .agent(Agent.POLICY)
                .riskPoints(riskPoints)
                .status(status)
                .reasons(reasons)
                .build();


    }

    //check each line(procedure) form claim
    private LineResult checkLine(ClaimRequest claim, ClaimRequest.Line line) {
        //get the context
        String context = buildContext(retrieve(claim, line));

        //build user prompt
        StringBuilder userPrompt = new StringBuilder("- Procedure (CPT code), policy number, and excerpts details: \n")
                .append(String.format("Policy number: %s \n", claim.policyNumber()))
                .append(String.format("Procedure (CPT): %s \n", line.cptCode()))
                .append(String.format("Policy excerpts: \n %s ", context));

        System.out.printf(userPrompt.toString());

        //call llm
        return chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(userPrompt.toString())
                .call()
                .entity(LineResult.class);
    }

    //retrieve claim's relevant information from vector store
    private List<SearchResponse> retrieve(ClaimRequest claim, ClaimRequest.Line line) {
        String query = String.format("CPT %s prior authorization required, coverage, exclusions, medical necessity for policy %s", line.cptCode(), claim.policyNumber());
        return policySearchService.search(query, 6);
    }

    //build the context to send to llm
    private String buildContext(List<SearchResponse> chunks) {
        StringBuilder context = new StringBuilder("");
        for (SearchResponse chunk : chunks) {
            context.append(String.format("[%s, page %s] \n %s \n\n", chunk.sourceFile(), chunk.pageNumber(), chunk.text()));
        }
        return context.toString();
    }

    private record LineResult(boolean excluded, boolean priorAuthRequired, Optional<List<String>> reasons) {
    }
}
