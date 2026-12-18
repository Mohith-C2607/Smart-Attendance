package com.attendance.dto;

import com.attendance.model.*;
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Request and response records for the whole API, grouped by area. */
public final class Dtos {
    private Dtos() {}

    // ------------------------------------------------------------------ auth and users
    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {}

    /** Any role field sent by the client is ignored: public registration only creates TEACHERs (FR-AUTH-04). */
    public record RegisterRequest(@NotBlank @Size(max = 120) String name,
                                  @NotBlank @Email @Size(max = 160) String email,
                                  @NotBlank @Size(min = 8, max = 72) String password) {}

    public record AuthResponse(String token, Long userId, String name, String email, Role role) {}
    public record MessageResponse(String message) {}

    public record UserDto(Long id, String name, String email, Role role, UserStatus status) {
        public static UserDto of(User u) {
            return new UserDto(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.getStatus());
        }
    }

    public record CreateUserRequest(@NotBlank @Size(max = 120) String name,
                                    @NotBlank @Email @Size(max = 160) String email,
                                    @NotBlank @Size(min = 8, max = 72) String password,
                                    @NotNull Role role) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 8, max = 72) String newPassword) {}
    public record ResetPasswordRequest(@NotBlank @Size(min = 8, max = 72) String newPassword) {}
    public record SetStatusRequest(@NotNull UserStatus status) {}

    // ------------------------------------------------------------------ classes
    public record ClassRequest(@NotBlank @Size(max = 40) String code,
                               @NotBlank @Size(max = 160) String name,
                               @Size(max = 40) String section,
                               @NotBlank @Size(max = 40) String term,
                               @DecimalMin("0.05") @DecimalMax("1.0") Double matchThreshold,
                               Boolean archived) {}

    public record ClassDto(Long id, String code, String name, String section, String term, boolean archived,
                           Double matchThreshold, long studentCount, List<UserDto> teachers) {}

    public record IdsRequest(@NotNull Set<Long> ids) {}

    // ------------------------------------------------------------------ students
    public record StudentRequest(@NotBlank @Size(max = 40) String rollNo,
                                 @NotBlank @Size(max = 120) String name,
                                 @Email @Size(max = 160) String email,
                                 Boolean active,
                                 Set<Long> classIds) {}

    public enum TemplateStatus { NONE, CURRENT, OUTDATED }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record StudentDto(Long id, String rollNo, String name, String email, boolean active,
                             TemplateStatus templateStatus, Instant consentAt, List<Long> classIds) {}

    public record RowError(int row, String message) {}
    public record ImportResult(int created, List<RowError> errors) {}

    public record QualityInfo(int imageIndex, int faceSizePx, double blurScore, double detScore) {}
    public record EnrollResponse(StudentDto student, List<QualityInfo> quality) {}

    // ------------------------------------------------------------------ sessions and attendance
    public record SessionRequest(@NotNull Long classId, @NotNull Instant startsAt, @NotNull Instant endsAt) {}

    public record SessionDto(Long id, Long classId, String classCode, String className, Long teacherId,
                             String teacherName, Instant startsAt, Instant endsAt, SessionStatus status,
                             Instant finalizedAt) {}

    public record AttendanceRow(Long id, Long studentId, String rollNo, String name, AttendanceStatus status,
                                Double score, AttendanceSource source, Instant markedAt, boolean hasTemplate) {}

    public record Box(int x, int y, int w, int h) {}

    public record ReviewItem(Long id, Box box, int imageWidth, int imageHeight, Long suggestedStudentId,
                             String suggestedName, double score, boolean flagged, String flagReason) {}

    public record SessionDetail(SessionDto session, List<AttendanceRow> attendance, List<ReviewItem> review,
                                long present, long enrolled) {}

    public record AttendanceUpdate(@NotNull AttendanceStatus status, @NotBlank @Size(max = 500) String reason) {}

    public record ScanFace(Box box, Long studentId, String rollNo, String name, double score, boolean matched,
                           boolean flagged, String flagReason) {}

    public record ScanResult(List<ScanFace> faces, int imageWidth, int imageHeight, long present, long enrolled,
                             int processingMs, int skippedOutdatedTemplates, int studentsWithoutTemplate) {}

    /** Boxes only, from the fast detect-only call used for the 1 s live refresh. */
    public record DetectResponse(List<Box> faces, int imageWidth, int imageHeight, int processingMs) {}

    /** One row of the teacher's "Attendance sheets" list. savedAt/fileName are null until a sheet is exported. */
    public record SheetDto(Long sessionId, Long classId, String classCode, String className, String section,
                           Instant startsAt, Instant endsAt, SessionStatus status, long present, long enrolled,
                           Instant savedAt, String fileName) {}

    public record SessionUpdate(Long sessionId, long present, long enrolled, SessionStatus status, Instant at) {}

    public record AuditDto(Long id, Long attendanceId, String rollNo, String studentName, String changedBy,
                           AttendanceStatus oldStatus, AttendanceStatus newStatus, String reason, Instant changedAt) {}

    // ------------------------------------------------------------------ reports
    public record ReportRow(Long studentId, String rollNo, String name, long present, long late, long excused,
                            long absent, long counted, Double percentage, boolean belowMinimum) {}

    public record ClassReport(Long classId, String classCode, String className, LocalDate from, LocalDate to,
                              long sessions, double minPercentage, List<ReportRow> rows) {}

    public record Dashboard(long classes, long enrolledStudents, long sessionsToday, Double averageAttendance30d) {}

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}
}
