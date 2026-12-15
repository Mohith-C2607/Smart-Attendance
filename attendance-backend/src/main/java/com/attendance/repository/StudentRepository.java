package com.attendance.repository;

import com.attendance.model.Student;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StudentRepository extends JpaRepository<Student, Long> {
    boolean existsByRollNoIgnoreCase(String rollNo);
    Optional<Student> findByRollNoIgnoreCase(String rollNo);

    @Query("""
            select s from Student s
            where lower(s.name) like lower(concat('%', :q, '%')) or lower(s.rollNo) like lower(concat('%', :q, '%'))
            """)
    Page<Student> search(@Param("q") String q, Pageable pageable);

    @Query("""
            select distinct s from Student s join s.classes c join c.teachers t
            where t.id = :userId
              and (lower(s.name) like lower(concat('%', :q, '%')) or lower(s.rollNo) like lower(concat('%', :q, '%')))
            """)
    Page<Student> searchForTeacher(@Param("userId") Long userId, @Param("q") String q, Pageable pageable);

    @Query("select count(s) > 0 from Student s join s.classes c join c.teachers t where s.id = :studentId and t.id = :userId")
    boolean isInTeachersClass(@Param("studentId") Long studentId, @Param("userId") Long userId);
}
