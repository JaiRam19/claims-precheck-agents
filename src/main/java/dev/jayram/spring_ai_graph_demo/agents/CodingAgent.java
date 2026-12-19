package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.CptCode;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.domain.Icd10Code;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.CptCodeRepository;
import dev.jayram.spring_ai_graph_demo.repository.Icd10CodeRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Slf4j
@Component
public class CodingAgent {

    private final ChatClient chatClient;
    private final CptCodeRepository cptCodeRepository;
    private final Icd10CodeRepository icd10CodeRepository;

    private static final String SYSTEM_PROMPT = """
            You are a medical coding reviewer for a US health insurer.
            You get the diagnosis codes (ICD-10) and the procedure codes (CPT) of one claim,
            each with its description. Decide whether the procedures are medically reasonable
            for the diagnoses.
            
            Rules:
            - Judge only from the codes and descriptions you are given. Do not invent codes or facts.
            - consistent = true when every procedure is a reasonable service for at least one diagnosis.
            - consistent = false when a procedure does not fit any diagnosis. Name the CPT code, the
              diagnoses and the reason in one short sentence.
            - One short sentence per problem. No advice, no extra text.
            """;

    public CodingAgent(ChatClient.Builder chatClient, CptCodeRepository cptCodeRepository, Icd10CodeRepository icd10CodeRepository) {
        this.chatClient = chatClient
                .build();
        this.cptCodeRepository = cptCodeRepository;
        this.icd10CodeRepository = icd10CodeRepository;
    }


    public Finding check(ClaimRequest claim) {

        try{
            CodingResult result = chatClient.prompt()
                    .system(SYSTEM_PROMPT)
                    .user(buildUserPrompt(claim))
                    .call()
                    .entity(CodingResult.class);

            if(Objects.isNull(result)){
                return Finding.builder()
                        .agent(Agent.CODING)
                        .riskPoints(0)
                        .reasons(List.of("No Results from LLM call"))
                        .build();
            }

            if(result.consistent()){
                return Finding.builder()
                        .agent(Agent.CODING)
                        .status(FindingStatus.PASS)
                        .riskPoints(0)
                        .build();
            }

            return Finding.builder()
                    .agent(Agent.CODING)
                    .status(FindingStatus.WARN)
                    .riskPoints(30)
                    .reasons(result.reasons())
                    .build();

        }catch(Exception e){
            log.warn("CodingAgent::check - CodingAgent has failed due to : {}", e.getMessage());
            return Finding.builder()
                    .agent(Agent.CODING)
                    .riskPoints(0)
                    .reasons(List.of("Coding review unavailable, needs manual check"))
                    .build();
        }



    }

    private String buildUserPrompt(ClaimRequest claim) {

        if (Objects.isNull(claim)) return "";

        StringBuilder userPrompt = new StringBuilder("These are the Diagnoses and Procedures \n Diagnoses: \n");

        //append icd codes and descriptions
        claim.diagnosisCodes().forEach(code -> {
            Optional<Icd10Code> icdCode = icd10CodeRepository.findById(code);
            if (icdCode.isPresent()) {
                userPrompt.append(String.format("- %s : %s \n", code, icdCode.get().getDescription()));
            } else {
                userPrompt.append(String.format("- %s : %s \n", code, "unknown code"));
            }
        });

        userPrompt.append("Procedures: \n");

        //append procedures
        claim.lines().forEach(procedure -> {
            Optional<CptCode> cptCode = cptCodeRepository.findById(procedure.cptCode());
            if (cptCode.isPresent()) {
                userPrompt.append(String.format("- %s : %s \n", procedure, cptCode.get().getDescription()));
            } else {
                userPrompt.append(String.format("- %s : %s \n", procedure, "unknown code"));
            }
        });

        return userPrompt.toString();
    }


    private record CodingResult(boolean consistent, List<String> reasons) {
    }


}
