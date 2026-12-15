package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.model.*;
import com.attendance.repository.*;
import com.attendance.security.AuthUser;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class SessionService {
    private final ClassSessionRepository sessions;
    private final ClassroomRepository classes;
    private final AttendanceRepository attendance;
    private final AttendanceAuditRepository audits;
    private final DetectionRepository detections;
    private final FaceTemplateRepository templates;
    private final StudentRepository students;
    private final UserRepository users;
    private final AccessService access;
    private final SessionEvents events;

    /** FR-ATT-01. Every active enrolled student starts ABSENT; scans and overrides change that (FR-ATT-05). */
    public SessionDto create(AuthUser user, SessionRequest req) {
        Classroom c = access.requireClassAccess(user, req.classId());
        if (c.isArchived()) throw ApiException.conflict("This class is archived.", "CLASS_ARCHIVED");
        if (!req.endsAt().isAfter(req.startsAt())) throw ApiException.badRequest("End time must be after start time.");

        ClassSession s = new ClassSession();
        s.setClassroom(c);
        s.setTeacher(users.getReferenceById(user.id()));
        s.setStartsAt(req.startsAt());
        s.setEndsAt(req.endsAt());
        sessions.save(s);

        List<Attendance> rows = new ArrayList<>();
        for (Student st : classes.findActiveStudents(c.getId())) {
            Attendance a = new Attendance();
            a.setSession(s);
            a.setStudent(st);
            rows.add(a);
        }
        attendance.saveAll(rows);
        return toDto(sessions.findDetailById(s.getId()).orElseThrow());
    }

    @Transactional(readOnly = true)
    public List<SessionDto> list(AuthUser user, Long classId) {
        List<ClassSession> found;
        if (classId != null) {
            access.requireClassAccess(user, classId);
            found = sessions.findByClass(classId);
        } else if (user.isAdmin()) {
            found = sessions.findRecent(PageRequest.of(0, 100));
        } else {
            found = sessions.findByTeacher(user.id(), PageRequest.of(0, 100));
        }
        return found.stream().map(this::toDto).toList();
    }

    @Transactional(readOnly = true)
    public SessionDetail detail(AuthUser user, Long id) {
        ClassSession s = access.requireSessionView(user, id);
        List<Attendance> rows = attendance.findBySession(id);
        Set<Long> withTemplate = rows.isEmpty() ? Set.of()
                : new HashSet<>(templates.findStudentIdsWithTemplate(rows.stream().map(a -> a.getStudent().getId()).toList()));
        List<AttendanceRow> out = rows.stream().map(a -> new AttendanceRow(a.getId(), a.getStudent().getId(),
                a.getStudent().getRollNo(), a.getStudent().getName(), a.getStatus(), a.getScore(), a.getSource(),
                a.getMarkedAt(), withTemplate.contains(a.getStudent().getId()))).toList();

        List<Detection> unresolved = detections.findBySessionIdAndMatchedFalseOrderByIdAsc(id);
        Map<Long, String> names = unresolved.stream().map(Detection::getStudentId).filter(Objects::nonNull).distinct()
                .collect(Collectors.toMap(sid -> sid, sid -> students.findById(sid).map(Student::getName).orElse("")));
        List<ReviewItem> review = unresolved.stream().map(d -> new ReviewItem(d.getId(),
                new Box(d.getBoxX(), d.getBoxY(), d.getBoxW(), d.getBoxH()), d.getImageW(), d.getImageH(),
                d.getStudentId(), d.getStudentId() == null ? null : names.get(d.getStudentId()),
                d.getScore(), d.isFlagged(), d.getFlagReason())).toList();

        return new SessionDetail(toDto(s), out, review, events.present(id), rows.size());
    }

    /** FR-ATT-08: the Teacher confirms the results; the session is then locked. */
    public SessionDto finalizeSession(AuthUser user, Long id) {
        ClassSession s = access.requireSessionOwner(user, id);
        if (s.getStatus() == SessionStatus.FINALIZED) throw ApiException.conflict("Session is already finalized.", "ALREADY_FINALIZED");
        s.setStatus(SessionStatus.FINALIZED);
        s.setFinalizedAt(java.time.Instant.now());
        sessions.save(s);
        events.publish(id, SessionStatus.FINALIZED);
        return toDto(s);
    }

    /** The Teacher has dealt with a review item (confirmed, rejected or assigned it by hand). */
    public void dismissReview(AuthUser user, Long sessionId, Long detectionId) {
        access.requireSessionOwner(user, sessionId);
        detections.deleteInSession(sessionId, detectionId);
    }

    @Transactional(readOnly = true)
    public List<AuditDto> audit(AuthUser user, Long id) {
        access.requireSessionView(user, id);
        return audits.findBySession(id).stream().map(a -> new AuditDto(a.getId(), a.getAttendance().getId(),
                a.getAttendance().getStudent().getRollNo(), a.getAttendance().getStudent().getName(),
                a.getChangedBy().getName(), a.getOldStatus(), a.getNewStatus(), a.getReason(), a.getChangedAt())).toList();
    }

    private SessionDto toDto(ClassSession s) {
        return new SessionDto(s.getId(), s.getClassroom().getId(), s.getClassroom().getCode(), s.getClassroom().getName(),
                s.getTeacher().getId(), s.getTeacher().getName(), s.getStartsAt(), s.getEndsAt(), s.getStatus(), s.getFinalizedAt());
    }
}
