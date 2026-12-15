package com.attendance.repository;

import com.attendance.model.Detection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DetectionRepository extends JpaRepository<Detection, Long> {
    List<Detection> findBySessionIdAndMatchedFalseOrderByIdAsc(Long sessionId);

    /** A new live scan replaces the previous live scan. */
    @Modifying
    @Query("delete from Detection d where d.sessionId = :sessionId and d.source = 'LIVE'")
    int deleteLive(@Param("sessionId") Long sessionId);

    /** Once a student is confidently matched, earlier review suggestions for them are obsolete. */
    @Modifying
    @Query("delete from Detection d where d.sessionId = :sessionId and d.studentId = :studentId and d.matched = false")
    int deleteOpenSuggestions(@Param("sessionId") Long sessionId, @Param("studentId") Long studentId);

    @Modifying
    @Query("delete from Detection d where d.id = :id and d.sessionId = :sessionId")
    int deleteInSession(@Param("sessionId") Long sessionId, @Param("id") Long id);
}
