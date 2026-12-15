package com.attendance.repository;

import com.attendance.model.AttendanceAudit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceAuditRepository extends JpaRepository<AttendanceAudit, Long> {
    @Query("""
            select au from AttendanceAudit au join fetch au.attendance a join fetch a.student join fetch au.changedBy
            where a.session.id = :sessionId order by au.changedAt desc
            """)
    List<AttendanceAudit> findBySession(@Param("sessionId") Long sessionId);
}
