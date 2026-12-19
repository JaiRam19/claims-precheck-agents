package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.Icd10Code;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface Icd10CodeRepository extends JpaRepository<Icd10Code, String> {
}
