package com.attendance.model;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "classes")
@Getter @Setter @NoArgsConstructor
public class Classroom {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 40)
    private String code;
    @Column(nullable = false, length = 160)
    private String name;
    @Column(nullable = false, length = 40)
    private String section = "";
    @Column(nullable = false, length = 40)
    private String term;
    @Column(nullable = false)
    private boolean archived;
    /** Per-class override of the AI match threshold (FR-AI-04); null = AI service default. */
    @Column(name = "match_threshold")
    private Double matchThreshold;

    @ManyToMany
    @JoinTable(name = "class_teachers", joinColumns = @JoinColumn(name = "class_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"))
    private Set<User> teachers = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "class_students", joinColumns = @JoinColumn(name = "class_id"),
            inverseJoinColumns = @JoinColumn(name = "student_id"))
    private Set<Student> students = new HashSet<>();
}
