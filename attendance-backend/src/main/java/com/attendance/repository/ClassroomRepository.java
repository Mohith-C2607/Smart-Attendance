package com.attendance.repository;

import com.attendance.model.Classroom;
import com.attendance.model.Student;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    List<Classroom> findByArchivedFalseOrderByCodeAsc();
    List<Classroom> findAllByOrderByCodeAsc();
    List<Classroom> findByTeachers_IdAndArchivedFalseOrderByCodeAsc(Long userId);
    boolean existsByIdAndTeachers_Id(Long classId, Long userId);
    boolean existsByCodeIgnoreCaseAndSectionIgnoreCaseAndTermIgnoreCase(String code, String section, String term);
    long countByArchivedFalse();

    @Query("select s from Classroom c join c.students s where c.id = :classId and s.active = true order by s.rollNo")
    List<Student> findActiveStudents(@Param("classId") Long classId);

    @Query("select count(s) from Classroom c join c.students s where c.id = :classId and s.active = true")
    long countActiveStudents(@Param("classId") Long classId);

    @Query("select c.id from Classroom c join c.students s where s.id = :studentId")
    List<Long> findIdsByStudent(@Param("studentId") Long studentId);
}
