package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.AgentFinding;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgentFindingRepository extends JpaRepository<AgentFinding, Long> {
    List<AgentFinding> findByClaimIdOrderByIdAsc(Long claimId);
}
