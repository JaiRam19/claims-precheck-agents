package dev.jayram.spring_ai_graph_demo.service;

import dev.jayram.spring_ai_graph_demo.domain.Claim;
import dev.jayram.spring_ai_graph_demo.domain.ClaimLine;
import dev.jayram.spring_ai_graph_demo.dto.ClaimRequest;
import dev.jayram.spring_ai_graph_demo.dto.ClaimResponse;
import dev.jayram.spring_ai_graph_demo.repository.ClaimRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    private final ClaimRepository claimRepository;

    public ClaimService(ClaimRepository claimRepository) {
        this.claimRepository = claimRepository;
    }

    /** Stores the claim as SUBMITTED. The agent graph (Phase 5) will pick it up from here. */
    @Transactional
    public ClaimResponse submit(ClaimRequest request) {
        Claim claim = new Claim(request.memberId(), request.policyNumber(),
                request.providerId(), request.serviceDate());
        if (request.diagnosisCodes() != null) {
            claim.getDiagnosisCodes().addAll(request.diagnosisCodes());
        }
        request.lines().forEach(l -> claim.addLine(new ClaimLine(l.cptCode(), l.units(), l.billedAmount())));
        return ClaimResponse.from(claimRepository.save(claim));
    }

    @Transactional(readOnly = true)
    public Optional<ClaimResponse> find(Long id) {
        return claimRepository.findById(id).map(ClaimResponse::from);
    }
}
