package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.config.AppProperties;
import com.attendance.exception.ApiException;
import com.attendance.model.*;
import com.attendance.repository.AttendanceAuditRepository;
import com.attendance.repository.AttendanceRepository;
import com.attendance.repository.FaceTemplateRepository;
import com.attendance.repository.UserRepository;
import com.attendance.security.AuthUser;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AttendanceService {
    private final AttendanceRepository attendance;
    private final AttendanceAuditRepository audits;
    private final UserRepository users;
    private final FaceTemplateRepository templates;
    private final AccessService access;
    private final SessionEvents events;
    private final AppProperties props;

    /** API-10 / FR-ATT-09 / FR-ATT-10. Every change writes an audit row with user, time, old and new value. */
    public AttendanceRow override(AuthUser user, Long attendanceId, AttendanceUpdate req) {
        Attendance a = attendance.findDetailById(attendanceId).orElseThrow(() -> ApiException.notFound("Attendance record not found."));
        ClassSession session = access.requireSessionOwner(user, a.getSession().getId());

        if (session.getStatus() == SessionStatus.FINALIZED && !user.isAdmin()) {
            Instant closes = session.getFinalizedAt().plus(Duration.ofDays(props.attendance().editWindowDays()));
            if (Instant.now().isAfter(closes))
                throw ApiException.forbidden("The edit window for this session has closed. Ask an Admin to change it.");
        }
        if (a.getStatus() == req.status()) throw ApiException.badRequest("The status is already " + req.status() + ".");

        AttendanceAudit au = new AttendanceAudit();
        au.setAttendance(a);
        au.setChangedBy(users.getReferenceById(user.id()));
        au.setOldStatus(a.getStatus());
        au.setNewStatus(req.status());
        au.setReason(req.reason().trim());
        audits.save(au);

        a.setStatus(req.status());
        a.setSource(AttendanceSource.MANUAL);
        a.setMarkedAt(req.status() == AttendanceStatus.ABSENT || req.status() == AttendanceStatus.EXCUSED ? null : Instant.now());
        attendance.save(a);
        attendance.flush();
        events.publish(session.getId(), session.getStatus());

        return new AttendanceRow(a.getId(), a.getStudent().getId(), a.getStudent().getRollNo(), a.getStudent().getName(),
                a.getStatus(), a.getScore(), a.getSource(), a.getMarkedAt(),
                !templates.findStudentIdsWithTemplate(java.util.List.of(a.getStudent().getId())).isEmpty());
    }
}
