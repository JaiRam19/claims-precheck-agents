package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.ClaimDecision;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimDecisionRepository extends JpaRepository<ClaimDecision, Long> {
    Optional<ClaimDecision> findByClaimId(Long claimId);
}
