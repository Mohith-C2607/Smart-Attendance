package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One detected face in one scan: result, score and box only (FR-ATT-11). */
@Entity
@Table(name = "session_detections")
@Getter @Setter @NoArgsConstructor
public class Detection {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_id", nullable = false)
    private Long sessionId;
    @Column(name = "student_id")
    private Long studentId;
    @Column(nullable = false)
    private double score;
    @Column(nullable = false)
    private boolean matched;
    @Column(nullable = false)
    private boolean flagged;
    @Column(name = "flag_reason", length = 40)
    private String flagReason;
    @Column(name = "box_x", nullable = false) private int boxX;
    @Column(name = "box_y", nullable = false) private int boxY;
    @Column(name = "box_w", nullable = false) private int boxW;
    @Column(name = "box_h", nullable = false) private int boxH;
    @Column(name = "image_w", nullable = false) private int imageW;
    @Column(name = "image_h", nullable = false) private int imageH;
    /** PHOTO (capture or upload, kept) or LIVE (continuous scanning, replaced by the next live scan). */
    @Column(nullable = false, length = 10)
    private String source = "PHOTO";
    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
