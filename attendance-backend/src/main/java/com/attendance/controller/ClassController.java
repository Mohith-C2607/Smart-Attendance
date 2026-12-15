package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.security.AuthUser;
import com.attendance.service.ClassService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** API-03 */
@RestController
@RequestMapping("/api/classes")
@RequiredArgsConstructor
public class ClassController {
    private final ClassService classes;

    @GetMapping
    public List<ClassDto> list(@AuthenticationPrincipal AuthUser user, @RequestParam(defaultValue = "false") boolean includeArchived) {
        return classes.list(user, includeArchived);
    }

    @GetMapping("/{id}")
    public ClassDto get(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return classes.get(user, id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ClassDto create(@Valid @RequestBody ClassRequest req) {
        return classes.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ClassDto update(@PathVariable Long id, @Valid @RequestBody ClassRequest req) {
        return classes.update(id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@PathVariable Long id) {
        classes.archive(id);
    }

    @PutMapping("/{id}/teachers")
    @PreAuthorize("hasRole('ADMIN')")
    public ClassDto setTeachers(@PathVariable Long id, @Valid @RequestBody IdsRequest req) {
        return classes.setTeachers(id, req);
    }

    @GetMapping("/{id}/students")
    public List<StudentDto> students(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return classes.listStudents(user, id);
    }

    @PostMapping("/{id}/students")
    @PreAuthorize("hasRole('ADMIN')")
    public ClassDto addStudents(@PathVariable Long id, @Valid @RequestBody IdsRequest req) {
        return classes.addStudents(id, req);
    }

    @DeleteMapping("/{id}/students/{studentId}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeStudent(@PathVariable Long id, @PathVariable Long studentId) {
        classes.removeStudent(id, studentId);
    }
}
