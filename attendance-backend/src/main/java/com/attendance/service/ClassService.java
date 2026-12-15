package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.Classroom;
import com.attendance.model.Role;
import com.attendance.model.Student;
import com.attendance.model.User;
import com.attendance.model.UserStatus;
import com.attendance.repository.ClassroomRepository;
import com.attendance.repository.StudentRepository;
import com.attendance.repository.UserRepository;
import com.attendance.security.AuthUser;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ClassService {
    private final ClassroomRepository classes;
    private final UserRepository users;
    private final StudentRepository students;
    private final AccessService access;
    private final StudentService studentService;

    @Transactional(readOnly = true)
    public List<ClassDto> list(AuthUser user, boolean includeArchived) {
        List<Classroom> found;
        if (user.isAdmin()) found = includeArchived ? classes.findAllByOrderByCodeAsc() : classes.findByArchivedFalseOrderByCodeAsc();
        else found = classes.findByTeachers_IdAndArchivedFalseOrderByCodeAsc(user.id());
        return found.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public ClassDto get(AuthUser user, Long id) {
        return toDto(access.requireClassAccess(user, id));
    }

    public ClassDto create(ClassRequest r) {
        String section = r.section() == null ? "" : r.section().trim();
        if (classes.existsByCodeIgnoreCaseAndSectionIgnoreCaseAndTermIgnoreCase(r.code().trim(), section, r.term().trim()))
            throw ApiException.conflict("A class with this code, section and term already exists.", "CLASS_EXISTS");
        Classroom c = new Classroom();
        apply(c, r, section);
        return toDto(classes.save(c));
    }

    public ClassDto update(Long id, ClassRequest r) {
        Classroom c = classes.findById(id).orElseThrow(() -> ApiException.notFound("Class not found."));
        apply(c, r, r.section() == null ? "" : r.section().trim());
        return toDto(c);
    }

    /** DELETE archives: sessions and attendance history are kept. */
    public void archive(Long id) {
        classes.findById(id).orElseThrow(() -> ApiException.notFound("Class not found.")).setArchived(true);
    }

    /** FR-CLS-02: replaces the set of assigned teachers. */
    public ClassDto setTeachers(Long id, IdsRequest req) {
        Classroom c = classes.findById(id).orElseThrow(() -> ApiException.notFound("Class not found."));
        List<User> found = users.findAllById(req.ids());
        if (found.size() != req.ids().size()) throw ApiException.badRequest("One or more users do not exist.");
        for (User u : found)
            if (u.getRole() != Role.TEACHER || u.getStatus() != UserStatus.ACTIVE)
                throw ApiException.badRequest(u.getName() + " is not an active Teacher.");
        c.getTeachers().clear();
        c.getTeachers().addAll(found);
        return toDto(c);
    }

    public ClassDto addStudents(Long id, IdsRequest req) {
        Classroom c = classes.findById(id).orElseThrow(() -> ApiException.notFound("Class not found."));
        List<Student> found = students.findAllById(req.ids());
        if (found.size() != req.ids().size()) throw ApiException.badRequest("One or more students do not exist.");
        for (Student s : found) {
            c.getStudents().add(s);
            s.getClasses().add(c);
        }
        return toDto(c);
    }

    public void removeStudent(Long id, Long studentId) {
        Classroom c = classes.findById(id).orElseThrow(() -> ApiException.notFound("Class not found."));
        Student s = students.findById(studentId).orElseThrow(() -> ApiException.notFound("Student not found."));
        c.getStudents().remove(s);
        s.getClasses().remove(c);
    }

    @Transactional(readOnly = true)
    public List<StudentDto> listStudents(AuthUser user, Long id) {
        access.requireClassAccess(user, id);
        return studentService.toDtos(classes.findActiveStudents(id), false);
    }

    private void apply(Classroom c, ClassRequest r, String section) {
        c.setCode(r.code().trim());
        c.setName(r.name().trim());
        c.setSection(section);
        c.setTerm(r.term().trim());
        c.setMatchThreshold(r.matchThreshold());
        if (r.archived() != null) c.setArchived(r.archived());
    }

    private ClassDto toDto(Classroom c) {
        Set<User> teachers = new HashSet<>(c.getTeachers());
        return new ClassDto(c.getId(), c.getCode(), c.getName(), c.getSection(), c.getTerm(), c.isArchived(),
                c.getMatchThreshold(), classes.countActiveStudents(c.getId()),
                teachers.stream().map(UserDto::of).sorted(java.util.Comparator.comparing(UserDto::name)).toList());
    }
}
