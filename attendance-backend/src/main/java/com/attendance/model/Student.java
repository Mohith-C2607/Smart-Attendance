package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "students")
@Getter @Setter @NoArgsConstructor
public class Student {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "roll_no", nullable = false, length = 40)
    private String rollNo;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(length = 160)
    private String email;
    @Column(nullable = false)
    private boolean active = true;
    /** Consent record: who captured it and when (NFR-PRV-04). */
    @Column(name = "consent_by")
    private Long consentBy;
    @Column(name = "consent_at")
    private Instant consentAt;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @ManyToMany(mappedBy = "students")
    private Set<Classroom> classes = new HashSet<>();
}
