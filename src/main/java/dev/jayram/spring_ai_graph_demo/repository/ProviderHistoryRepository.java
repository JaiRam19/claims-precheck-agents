package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.ProviderHistory;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderHistoryRepository extends JpaRepository<ProviderHistory, String> {
}
