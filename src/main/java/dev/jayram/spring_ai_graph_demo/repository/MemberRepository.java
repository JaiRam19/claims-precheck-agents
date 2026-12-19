package dev.jayram.spring_ai_graph_demo.repository;

import dev.jayram.spring_ai_graph_demo.domain.Member;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, String> {
}
