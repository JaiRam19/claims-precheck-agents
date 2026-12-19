package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.CptCode;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CptCodeRepository extends JpaRepository<CptCode, String> {
}
