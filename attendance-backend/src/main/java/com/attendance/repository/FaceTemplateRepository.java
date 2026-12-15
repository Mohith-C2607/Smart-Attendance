package com.attendance.repository;

import com.attendance.model.FaceTemplate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FaceTemplateRepository extends JpaRepository<FaceTemplate, Long> {
    @Query("select ft from FaceTemplate ft where ft.student.id = :studentId")
    Optional<FaceTemplate> findByStudentId(@Param("studentId") Long studentId);

    @Query("select ft from FaceTemplate ft join fetch ft.student where ft.student.id in :ids")
    List<FaceTemplate> findByStudentIdIn(@Param("ids") Collection<Long> ids);

    @Query("select ft.student.id from FaceTemplate ft where ft.student.id in :ids")
    List<Long> findStudentIdsWithTemplate(@Param("ids") Collection<Long> ids);

    @Query("select ft from FaceTemplate ft join fetch ft.student s where s.active = true and s.id <> :excludeId order by ft.id")
    List<FaceTemplate> findOthers(@Param("excludeId") Long excludeId, Pageable limit);

    @Modifying
    @Query("delete from FaceTemplate ft where ft.student.id = :studentId")
    int deleteByStudentId(@Param("studentId") Long studentId);

    @Query("select count(ft) from FaceTemplate ft where ft.student.active = true")
    long countActive();
}
