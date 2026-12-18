package com.attendance.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A saved .xlsx attendance sheet for one session (a snapshot of the data at export time). */
@Entity
@Table(name = "attendance_exports")
@Getter @Setter @NoArgsConstructor
public class AttendanceExport {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_id", nullable = false, unique = true)
    private Long sessionId;
    @Column(name = "exported_by", nullable = false)
    private Long exportedBy;
    @Column(name = "exported_at", nullable = false)
    private Instant exportedAt = Instant.now();
    @Column(name = "file_name", nullable = false, length = 200)
    private String fileName;
    @Column(nullable = false)
    private byte[] content;
}
