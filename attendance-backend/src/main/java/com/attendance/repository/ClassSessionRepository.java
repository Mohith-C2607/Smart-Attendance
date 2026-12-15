package com.attendance.repository;

import com.attendance.model.ClassSession;
import com.attendance.model.SessionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassSessionRepository extends JpaRepository<ClassSession, Long> {
    @Query("select s from ClassSession s join fetch s.classroom join fetch s.teacher where s.id = :id")
    Optional<ClassSession> findDetailById(@Param("id") Long id);

    @Query("select s from ClassSession s join fetch s.classroom join fetch s.teacher where s.classroom.id = :classId order by s.startsAt desc")
    List<ClassSession> findByClass(@Param("classId") Long classId);

    @Query("select s from ClassSession s join fetch s.classroom join fetch s.teacher where s.teacher.id = :userId order by s.startsAt desc")
    List<ClassSession> findByTeacher(@Param("userId") Long userId, Pageable limit);

    @Query("select s from ClassSession s join fetch s.classroom join fetch s.teacher order by s.startsAt desc")
    List<ClassSession> findRecent(Pageable limit);

    @Query("select count(s) from ClassSession s where s.classroom.id = :classId and s.status = :status and s.startsAt >= :from and s.startsAt < :to")
    long countInRange(@Param("classId") Long classId, @Param("status") SessionStatus status,
                      @Param("from") Instant from, @Param("to") Instant to);

    @Query("select count(s) from ClassSession s where s.startsAt >= :from and s.startsAt < :to")
    long countStartingBetween(@Param("from") Instant from, @Param("to") Instant to);

    @Modifying
    @Query("delete from ClassSession s where s.startsAt < :cutoff")
    int deleteOlderThan(@Param("cutoff") Instant cutoff);
}
