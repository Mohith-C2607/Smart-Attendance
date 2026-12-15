package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "attendance")
@Getter @Setter @NoArgsConstructor
public class Attendance {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "session_id", nullable = false)
    private ClassSession session;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "student_id", nullable = false)
    private Student student;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private AttendanceStatus status = AttendanceStatus.ABSENT;
    private Double score;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private AttendanceSource source = AttendanceSource.AUTO;
    @Column(name = "marked_at")
    private Instant markedAt;
}
