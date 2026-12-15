package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Append-only record of every manual change (FR-ATT-09). */
@Entity
@Table(name = "attendance_audit")
@Getter @Setter @NoArgsConstructor
public class AttendanceAudit {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "attendance_id", nullable = false)
    private Attendance attendance;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "changed_by", nullable = false)
    private User changedBy;
    @Enumerated(EnumType.STRING) @Column(name = "old_status", nullable = false, length = 20)
    private AttendanceStatus oldStatus;
    @Enumerated(EnumType.STRING) @Column(name = "new_status", nullable = false, length = 20)
    private AttendanceStatus newStatus;
    @Column(nullable = false, columnDefinition = "text")
    private String reason;
    @Column(name = "changed_at", nullable = false)
    private Instant changedAt = Instant.now();
}
