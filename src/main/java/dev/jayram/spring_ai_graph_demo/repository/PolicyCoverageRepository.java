package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.PolicyCoverage;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyCoverageRepository extends JpaRepository<PolicyCoverage, Long> {
    Optional<PolicyCoverage> findByPolicyNumberAndCptCode(String policyNumber, String cptCode);
}
