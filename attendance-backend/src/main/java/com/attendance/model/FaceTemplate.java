package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "face_templates")
@Getter @Setter @NoArgsConstructor
public class FaceTemplate {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, unique = true)
    private Student student;
    /** AES-256-GCM blob: 12-byte IV followed by ciphertext + tag. */
    @Column(nullable = false)
    private byte[] template;
    @Column(name = "model_version", nullable = false, length = 60)
    private String modelVersion;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
