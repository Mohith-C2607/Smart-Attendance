package com.attendance.repository;

import com.attendance.model.AttendanceExport;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceExportRepository extends JpaRepository<AttendanceExport, Long> {
    /** Everything except the file bytes, so listing sheets stays cheap. */
    interface Meta {
        Long getSessionId();
        Instant getExportedAt();
        String getFileName();
    }

    Optional<AttendanceExport> findBySessionId(Long sessionId);

    @Query("select e.sessionId as sessionId, e.exportedAt as exportedAt, e.fileName as fileName from AttendanceExport e where e.sessionId in :ids")
    List<Meta> findMeta(@Param("ids") Collection<Long> ids);
}
