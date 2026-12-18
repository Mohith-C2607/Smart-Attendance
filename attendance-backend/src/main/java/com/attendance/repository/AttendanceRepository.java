package com.attendance.repository;

import com.attendance.model.Attendance;
import com.attendance.model.AttendanceStatus;
import com.attendance.model.SessionStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceRepository extends JpaRepository<Attendance, Long> {
    interface StatusCount {
        Long getStudentId();
        AttendanceStatus getStatus();
        long getCnt();
    }

    interface SessionStatusCount {
        Long getSessionId();
        AttendanceStatus getStatus();
        long getCnt();
    }

    @Query("select a.session.id as sessionId, a.status as status, count(a) as cnt from Attendance a where a.session.id in :ids group by a.session.id, a.status")
    List<SessionStatusCount> countBySessions(@Param("ids") Collection<Long> ids);

    @Query("select a from Attendance a join fetch a.student where a.session.id = :sessionId order by a.student.rollNo")
    List<Attendance> findBySession(@Param("sessionId") Long sessionId);

    @Query("select a from Attendance a join fetch a.session s join fetch s.classroom join fetch s.teacher join fetch a.student where a.id = :id")
    Optional<Attendance> findDetailById(@Param("id") Long id);

    long countBySessionId(Long sessionId);
    long countBySessionIdAndStatusIn(Long sessionId, Collection<AttendanceStatus> statuses);

    @Query("""
            select a.student.id as studentId, a.status as status, count(a) as cnt
            from Attendance a
            where a.session.classroom.id = :classId and a.session.status = :sessionStatus
              and a.session.startsAt >= :from and a.session.startsAt < :to
            group by a.student.id, a.status
            """)
    List<StatusCount> countByStudentAndStatus(@Param("classId") Long classId,
                                              @Param("sessionStatus") SessionStatus sessionStatus,
                                              @Param("from") Instant from, @Param("to") Instant to);

    @Query("""
            select count(a) from Attendance a
            where a.session.status = :sessionStatus and a.session.startsAt >= :from and a.session.startsAt < :to
              and a.status in :statuses
            """)
    long countInRange(@Param("sessionStatus") SessionStatus sessionStatus, @Param("from") Instant from,
                      @Param("to") Instant to, @Param("statuses") Collection<AttendanceStatus> statuses);
}
