package dev.jayram.spring_ai_graph_demo.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

@Entity
public class Provider {
    @Id
    private String id;
    private String name;
    private String specialty;

    protected Provider() {}

    public String getId() { return id; }
    public String getName() { return name; }
    public String getSpecialty() { return specialty; }
}
