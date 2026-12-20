package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.Claim;
import dev.jayram.spring_ai_graph_demo.domain.CptCode;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.domain.ProviderHistory;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.ClaimRepository;
import dev.jayram.spring_ai_graph_demo.repository.CptCodeRepository;
import dev.jayram.spring_ai_graph_demo.repository.ProviderHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class FraudAgent {

    private final ProviderHistoryRepository providerHistoryRepository;
    private final ClaimRepository claimRepository;
    private final CptCodeRepository cptCodeRepository;

    public Finding check(ClaimRequest claim){
        List<String> reasons = new ArrayList<>();
        boolean duplicate = false;
        int riskPoints = 0;
        boolean billedOver = false;
        BigDecimal totalStandardAmount = BigDecimal.ZERO;
        int knownLines = 0;
        FindingStatus status;

        if(Objects.nonNull(claim.serviceDate())){
            List<Claim> memberClaims = claimRepository.findByMemberIdAndProviderIdAndServiceDate(
                    claim.memberId(),
                    claim.providerId(),
                    claim.serviceDate()
            );

            if(!memberClaims.isEmpty()){
                duplicate = true;
                reasons.add(String.format("Possible duplicate of claim %s (same member, provider and date of service)", memberClaims.get(0).getId()));
            }
        }


        for(ClaimRequest.Line line : claim.lines()){

            Optional<CptCode> cptCode = cptCodeRepository.findById(line.cptCode());

            if(!cptCode.isPresent()) continue;

            BigDecimal billedAmountPerUnit = line.billedAmount().divide(BigDecimal.valueOf(line.units()), 2, RoundingMode.HALF_UP);
            BigDecimal doubleOfStandardAmount = cptCode.get().getStandardAmount().multiply(BigDecimal.valueOf(2));

            int percentage = billedAmountPerUnit.compareTo(doubleOfStandardAmount);
            if(percentage > 0){
                billedOver = true;
                reasons.add(String.format("CPT %s billed %s per unit is above 200%% of the standard amount %s", line.cptCode(), billedAmountPerUnit,cptCode.get().getStandardAmount()));
            }

            totalStandardAmount = totalStandardAmount.add(cptCode.get().getStandardAmount());
            knownLines++;
        }

        if(billedOver) riskPoints = 20;


        Optional<ProviderHistory> providerHistory = providerHistoryRepository.findById(claim.providerId());

        if(providerHistory.isPresent()){
            //check denial rate
            if(providerHistory.get().denialRate() > 0.40){
                riskPoints += 35;
                reasons.add(String.format("Provider %s denial rate is %s%%, above 40%%", providerHistory.get().getProviderId(), providerHistory.get().denialRate()*100));
            } else if (providerHistory.get().denialRate() > 0.25) {
                riskPoints += 20;
                reasons.add(String.format("Provider %s denial rate is %s%%, above 25%%", providerHistory.get().getProviderId(), providerHistory.get().denialRate()*100));
            }

            //check provider average billed amount against twice the average standard amount of this claim's codes
            if(knownLines > 0){
                BigDecimal avgStandardAmount = totalStandardAmount.divide(BigDecimal.valueOf(knownLines), 2, RoundingMode.HALF_UP);
                BigDecimal doubleOfAvgStandardAmount = avgStandardAmount.multiply(BigDecimal.valueOf(2));
                if(providerHistory.get().getAvgBilledAmount().compareTo(doubleOfAvgStandardAmount) > 0){
                    riskPoints += 20;
                    reasons.add(String.format("Provider %s average billed amount %s is above 200%% of the standard amount %s",
                            providerHistory.get().getProviderId(), providerHistory.get().getAvgBilledAmount(), avgStandardAmount));
                }
            }
        }

        if(duplicate){
            status = FindingStatus.FAIL;
        } else if (riskPoints > 0) {
            status = FindingStatus.WARN;
        }else {
            status = FindingStatus.PASS;
        }


        return Finding.builder()
                .agent(Agent.FRAUD)
                .status(status)
                .riskPoints(riskPoints)
                .reasons(reasons)
                .build();
    }
}
