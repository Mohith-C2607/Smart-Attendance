package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.Classroom;
import com.attendance.model.FaceTemplate;
import com.attendance.model.Student;
import com.attendance.repository.ClassroomRepository;
import com.attendance.repository.FaceTemplateRepository;
import com.attendance.repository.StudentRepository;
import com.attendance.security.AuthUser;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
@Transactional
public class StudentService {
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final int MAX_IMPORT_ROWS = 5000;

    private final StudentRepository students;
    private final ClassroomRepository classes;
    private final FaceTemplateRepository templates;
    private final AccessService access;
    private final AiClient ai;

    @Transactional(readOnly = true)
    public PageResponse<StudentDto> search(AuthUser user, String q, int page, int size) {
        String query = q == null ? "" : q.trim();
        PageRequest pr = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200), Sort.by("rollNo"));
        Page<Student> p = user.isAdmin() ? students.search(query, pr) : students.searchForTeacher(user.id(), query, pr);
        return new PageResponse<>(toDtos(p.getContent(), false), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public StudentDto get(AuthUser user, Long id) {
        Student s = students.findById(id).orElseThrow(() -> ApiException.notFound("Student not found."));
        if (!user.isAdmin() && !students.isInTeachersClass(id, user.id()))
            throw ApiException.forbidden("This student is not in one of your classes.");
        return toDtos(List.of(s), true).get(0);
    }

    public StudentDto create(StudentRequest r) {
        if (students.existsByRollNoIgnoreCase(r.rollNo().trim()))
            throw ApiException.conflict("Roll number already exists.", "ROLL_EXISTS");
        Student s = new Student();
        s.setRollNo(r.rollNo().trim());
        s.setName(r.name().trim());
        s.setEmail(blankToNull(r.email()));
        s.setActive(r.active() == null || r.active());
        students.save(s);
        if (r.classIds() != null) syncClasses(s, r.classIds());
        return toDtos(List.of(s), true).get(0);
    }

    public StudentDto update(Long id, StudentRequest r) {
        Student s = students.findById(id).orElseThrow(() -> ApiException.notFound("Student not found."));
        String roll = r.rollNo().trim();
        if (!roll.equalsIgnoreCase(s.getRollNo()) && students.existsByRollNoIgnoreCase(roll))
            throw ApiException.conflict("Roll number already exists.", "ROLL_EXISTS");
        s.setRollNo(roll);
        s.setName(r.name().trim());
        s.setEmail(blankToNull(r.email()));
        if (r.active() != null) {
            if (s.isActive() && !r.active()) templates.deleteByStudentId(id);   // FR-CLS-05, NFR-PRV-02
            s.setActive(r.active());
        }
        if (r.classIds() != null) syncClasses(s, r.classIds());
        return toDtos(List.of(s), true).get(0);
    }

    /** FR-ENR-07 */
    public void deleteTemplate(Long id) {
        if (!students.existsById(id)) throw ApiException.notFound("Student not found.");
        templates.deleteByStudentId(id);
    }

    /** FR-CLS-04: columns roll_no, name, optional email. A bad row is reported, never fatal. */
    public ImportResult importCsv(MultipartFile file, Long classId) {
        if (file == null || file.isEmpty()) throw ApiException.badRequest("CSV file is missing.");
        if (file.getSize() > 1_000_000) throw ApiException.badRequest("CSV is larger than 1 MB.");
        Classroom target = classId == null ? null
                : classes.findById(classId).orElseThrow(() -> ApiException.notFound("Class not found."));
        String text;
        try {
            text = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw ApiException.badRequest("CSV could not be read.");
        }
        if (text.startsWith("\uFEFF")) text = text.substring(1);

        CSVFormat format = CSVFormat.DEFAULT.builder().setHeader().setSkipHeaderRecord(true)
                .setIgnoreHeaderCase(true).setTrim(true).setIgnoreEmptyLines(true).build();
        List<RowError> errors = new ArrayList<>();
        int created = 0;
        Set<String> seen = new HashSet<>();
        try (CSVParser parser = format.parse(new StringReader(text))) {
            Map<String, Integer> header = parser.getHeaderMap();
            if (!header.containsKey("roll_no") || !header.containsKey("name"))
                throw ApiException.badRequest("CSV must have the header columns: roll_no, name (and optionally email).");
            boolean hasEmail = header.containsKey("email");
            for (CSVRecord rec : parser) {
                int row = (int) rec.getRecordNumber() + 1;   // header is row 1
                if (row - 1 > MAX_IMPORT_ROWS) {
                    errors.add(new RowError(row, "Import stopped: more than " + MAX_IMPORT_ROWS + " rows."));
                    break;
                }
                String roll = rec.get("roll_no");
                String name = rec.get("name");
                String email = hasEmail && rec.isSet("email") ? blankToNull(rec.get("email")) : null;
                String problem = null;
                if (roll.isBlank() || roll.length() > 40) problem = "roll_no is required (40 characters at most).";
                else if (name.isBlank() || name.length() > 120) problem = "name is required (120 characters at most).";
                else if (email != null && (email.length() > 160 || !EMAIL.matcher(email).matches())) problem = "email is not valid.";
                else if (!seen.add(roll.toLowerCase())) problem = "roll_no appears twice in this file.";
                else if (students.existsByRollNoIgnoreCase(roll)) problem = "roll_no already exists.";
                if (problem != null) {
                    errors.add(new RowError(row, problem));
                    continue;
                }
                Student s = new Student();
                s.setRollNo(roll);
                s.setName(name);
                s.setEmail(email);
                students.save(s);
                if (target != null) {
                    target.getStudents().add(s);
                    s.getClasses().add(target);
                }
                created++;
            }
        } catch (IOException | IllegalArgumentException e) {
            throw ApiException.badRequest("CSV could not be parsed.");
        }
        return new ImportResult(created, errors);
    }

    /** Maps students to DTOs with two batched queries instead of one per row. */
    @Transactional(readOnly = true)
    public List<StudentDto> toDtos(Collection<Student> list, boolean withClasses) {
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Student::getId).toList();
        Map<Long, String> modelByStudent = templates.findByStudentIdIn(ids).stream()
                .collect(Collectors.toMap(t -> t.getStudent().getId(), FaceTemplate::getModelVersion));
        String current = modelByStudent.isEmpty() ? null : ai.modelVersion();
        List<StudentDto> out = new ArrayList<>();
        for (Student s : list) {
            String model = modelByStudent.get(s.getId());
            TemplateStatus status = model == null ? TemplateStatus.NONE
                    : (current == null || current.equals(model)) ? TemplateStatus.CURRENT : TemplateStatus.OUTDATED;
            out.add(new StudentDto(s.getId(), s.getRollNo(), s.getName(), s.getEmail(), s.isActive(), status,
                    s.getConsentAt(), withClasses ? classes.findIdsByStudent(s.getId()) : null));
        }
        return out;
    }

    private void syncClasses(Student s, Set<Long> wanted) {
        for (Classroom c : new HashSet<>(s.getClasses())) {
            if (!wanted.contains(c.getId())) {
                c.getStudents().remove(s);
                s.getClasses().remove(c);
            }
        }
        Set<Long> have = s.getClasses().stream().map(Classroom::getId).collect(Collectors.toSet());
        for (Long id : wanted) {
            if (have.contains(id)) continue;
            Classroom c = classes.findById(id).orElseThrow(() -> ApiException.badRequest("Class " + id + " does not exist."));
            c.getStudents().add(s);
            s.getClasses().add(c);
        }
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
