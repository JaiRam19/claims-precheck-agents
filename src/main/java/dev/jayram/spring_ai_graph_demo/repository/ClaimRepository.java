package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.Claim;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimRepository extends JpaRepository<Claim, Long> {
    /** Same member, provider and date: used by the Fraud Agent for duplicate-billing checks. */
    List<Claim> findByMemberIdAndProviderIdAndServiceDate(String memberId, String providerId, java.time.LocalDate serviceDate);
}
