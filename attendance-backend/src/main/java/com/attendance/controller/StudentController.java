package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.security.AuthUser;
import com.attendance.service.EnrollmentService;
import com.attendance.service.StudentService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** API-04, API-05, API-06 */
@RestController
@RequestMapping("/api/students")
@RequiredArgsConstructor
public class StudentController {
    private final StudentService students;
    private final EnrollmentService enrollment;

    @GetMapping
    public PageResponse<StudentDto> search(@AuthenticationPrincipal AuthUser user,
                                           @RequestParam(required = false) String q,
                                           @RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "50") int size) {
        return students.search(user, q, page, size);
    }

    @GetMapping("/{id}")
    public StudentDto get(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return students.get(user, id);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentDto create(@Valid @RequestBody StudentRequest req) {
        return students.create(req);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public StudentDto update(@PathVariable Long id, @Valid @RequestBody StudentRequest req) {
        return students.update(id, req);
    }

    @PostMapping(value = "/import", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN')")
    public ImportResult importCsv(@RequestPart("file") MultipartFile file, @RequestParam(required = false) Long classId) {
        return students.importCsv(file, classId);
    }

    @PostMapping(value = "/{id}/enroll", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('ADMIN')")
    public EnrollResponse enroll(@AuthenticationPrincipal AuthUser admin, @PathVariable Long id,
                                 @RequestPart("images") List<MultipartFile> images,
                                 @RequestParam boolean consent,
                                 @RequestParam(defaultValue = "false") boolean force) {
        return enrollment.enroll(admin, id, images, consent, force);
    }

    @DeleteMapping("/{id}/template")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTemplate(@PathVariable Long id) {
        students.deleteTemplate(id);
    }
}
