package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.FaceTemplate;
import com.attendance.model.Student;
import com.attendance.repository.FaceTemplateRepository;
import com.attendance.repository.StudentRepository;
import com.attendance.security.AuthUser;
import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** FR-ENR-01..07. Raw images live only in memory for the duration of this call. */
@Service
@RequiredArgsConstructor
public class EnrollmentService {
    private static final int DUPLICATE_CHECK_LIMIT = 500;

    private final StudentRepository students;
    private final FaceTemplateRepository templates;
    private final TemplateCrypto crypto;
    private final AiClient ai;
    private final StudentService studentService;

    public EnrollResponse enroll(AuthUser admin, Long studentId, List<MultipartFile> images, boolean consent, boolean force) {
        if (!consent) throw ApiException.badRequest("Consent for biometric processing must be confirmed before enrollment.");
        if (images == null || images.size() < 3 || images.size() > 5)
            throw ApiException.badRequest("Provide 3 to 5 face images.");
        images.forEach(ImageValidator::require);

        Student student = students.findById(studentId).orElseThrow(() -> ApiException.notFound("Student not found."));
        if (!student.isActive()) throw ApiException.conflict("Cannot enroll an inactive student.", "STUDENT_INACTIVE");

        List<byte[]> bytes = new ArrayList<>();
        try {
            for (MultipartFile f : images) bytes.add(f.getBytes());
        } catch (IOException e) {
            throw ApiException.badRequest("Images could not be read.");
        }

        String current = ai.modelVersion();
        List<AiClient.Candidate> others = templates.findOthers(studentId, PageRequest.of(0, DUPLICATE_CHECK_LIMIT)).stream()
                .filter(t -> current == null || current.equals(t.getModelVersion()))
                .map(t -> new AiClient.Candidate(t.getStudent().getId(), crypto.decrypt(t.getTemplate(), t.getStudent().getId())))
                .toList();

        AiClient.EnrollResult result = ai.enroll(bytes, others, null);

        if (!result.duplicates().isEmpty() && !force) {   // FR-ENR-06
            Map<Long, Student> byId = students.findAllById(result.duplicates().stream().map(AiClient.Duplicate::studentId).toList())
                    .stream().collect(Collectors.toMap(Student::getId, Function.identity()));
            String names = result.duplicates().stream()
                    .map(d -> byId.get(d.studentId()) == null ? "#" + d.studentId()
                            : byId.get(d.studentId()).getName() + " (" + byId.get(d.studentId()).getRollNo() + ")"
                            + String.format(Locale.ROOT, " %.0f%%", d.score() * 100))
                    .collect(Collectors.joining(", "));
            throw ApiException.conflict("This face closely matches an existing student: " + names
                    + ". Check the identity, or confirm to enroll anyway.", "DUPLICATE_FACE");
        }

        FaceTemplate ft = templates.findByStudentId(studentId).orElseGet(FaceTemplate::new);
        ft.setStudent(student);
        ft.setTemplate(crypto.encrypt(result.template(), studentId));
        ft.setModelVersion(result.modelVersion());
        ft.setCreatedAt(Instant.now());
        templates.save(ft);

        student.setConsentBy(admin.id());     // NFR-PRV-04
        student.setConsentAt(Instant.now());
        students.save(student);

        List<QualityInfo> quality = result.quality().stream()
                .map(q -> new QualityInfo(q.imageIndex(), q.faceSizePx(), q.blurScore(), q.detScore())).toList();
        return new EnrollResponse(studentService.toDtos(List.of(student), true).get(0), quality);
    }
}
