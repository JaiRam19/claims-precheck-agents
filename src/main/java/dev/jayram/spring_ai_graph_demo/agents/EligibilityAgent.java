package dev.jayram.spring_ai_graph_demo.agents;

import dev.jayram.spring_ai_graph_demo.agents.domain.Agent;
import dev.jayram.spring_ai_graph_demo.domain.FindingStatus;
import dev.jayram.spring_ai_graph_demo.domain.Policy;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.repository.MemberRepository;
import dev.jayram.spring_ai_graph_demo.repository.PolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class EligibilityAgent {

    private final MemberRepository memberRepository;
    private final PolicyRepository policyRepository;

    public Finding check(ClaimRequest request){
        List<String> reasons = new ArrayList<>();

        //check member
        boolean isMemberExist = memberRepository.existsById(request.memberId());
        if(!isMemberExist){
            reasons.add(String.format("Member %s not found", request.memberId()));
        }

        //check policy
        Optional<Policy> policy = policyRepository.findById(request.policyNumber());
        if(policy.isPresent()){
            if(!Objects.equals(policy.get().getMemberId(), request.memberId())){
                reasons.add(String.format("Policy %s does not belong to member %s",policy.get().getPolicyNumber(), request.memberId()));
            }
        }else{
            reasons.add(String.format("Policy %s not found", request.policyNumber()));
        }

        //check date of service
        if (policy.isPresent()
                && Objects.nonNull(request.serviceDate())
                && Objects.equals(policy.get().getMemberId(), request.memberId())
                && !policy.get().isActiveOn(request.serviceDate())) {
            Policy p = policy.get();
            if (!"ACTIVE".equals(p.getStatus())) {
                reasons.add(String.format("Policy %s is not active (status: %s)", p.getPolicyNumber(), p.getStatus()));
            } else {
                reasons.add(String.format("Policy %s was not in force on %s (coverage %s to %s)",
                        p.getPolicyNumber(), request.serviceDate(), p.getStartDate(), p.getEndDate()));
            }
        }

        FindingStatus status = reasons.isEmpty() ? FindingStatus.PASS : FindingStatus.FAIL;

        return Finding.builder()
                .agent(Agent.ELIGIBILITY)
                .status(status)
                .riskPoints(0)
                .reasons(reasons)
                .build();
    }
}
