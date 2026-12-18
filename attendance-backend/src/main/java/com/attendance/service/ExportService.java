package com.attendance.service;

import static com.attendance.dto.Dtos.SheetDto;
import static com.attendance.service.XlsxWriter.*;

import com.attendance.config.AppProperties;
import com.attendance.exception.ApiException;
import com.attendance.model.*;
import com.attendance.repository.*;
import com.attendance.security.AuthUser;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Excel attendance sheets: built on demand, saved per session, listed on the teacher's dashboard. */
@Service
@RequiredArgsConstructor
@Transactional
public class ExportService {
    public record ExportFile(String fileName, byte[] content) {}

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private final AccessService access;
    private final AttendanceRepository attendance;
    private final AttendanceAuditRepository audits;
    private final AttendanceExportRepository exports;
    private final ClassSessionRepository sessions;
    private final AppProperties props;

    private ZoneId zone() { return ZoneId.of(props.timeZone()); }
    private String when(Instant t) { return t == null ? "" : STAMP.format(t.atZone(zone())); }

    /** Builds the sheet from the current data and saves it (replacing the previous one for this session). */
    public SheetDto export(AuthUser user, Long sessionId) {
        ClassSession s = access.requireSessionView(user, sessionId);
        List<Attendance> rows = attendance.findBySession(sessionId);
        List<AttendanceAudit> changes = audits.findBySession(sessionId);
        Instant now = Instant.now();
        byte[] file;
        try {
            file = XlsxWriter.write(List.of(attendanceSheet(s, rows, now), changesSheet(changes)));
        } catch (IOException e) {
            throw new IllegalStateException("Could not build the Excel file.", e);
        }
        AttendanceExport e = exports.findBySessionId(sessionId).orElseGet(AttendanceExport::new);
        e.setSessionId(sessionId);
        e.setExportedBy(user.id());
        e.setExportedAt(now);
        e.setFileName(fileName(s));
        e.setContent(file);
        exports.save(e);
        long present = rows.stream().filter(a -> a.getStatus() == AttendanceStatus.PRESENT || a.getStatus() == AttendanceStatus.LATE).count();
        return toDto(s, present, rows.size(), e.getExportedAt(), e.getFileName());
    }

    @Transactional(readOnly = true)
    public ExportFile file(AuthUser user, Long sessionId) {
        access.requireSessionView(user, sessionId);
        AttendanceExport e = exports.findBySessionId(sessionId)
                .orElseThrow(() -> ApiException.notFound("No saved sheet for this session yet. Export it first."));
        return new ExportFile(e.getFileName(), e.getContent());
    }

    /** The teacher's own sessions (an Admin sees the latest of everyone), each with its saved sheet if there is one. */
    @Transactional(readOnly = true)
    public List<SheetDto> list(AuthUser user) {
        List<ClassSession> found = user.isAdmin() ? sessions.findRecent(PageRequest.of(0, 100)) : sessions.findByTeacher(user.id(), PageRequest.of(0, 100));
        if (found.isEmpty()) return List.of();
        List<Long> ids = found.stream().map(ClassSession::getId).toList();
        Map<Long, AttendanceExportRepository.Meta> meta = exports.findMeta(ids).stream()
                .collect(Collectors.toMap(AttendanceExportRepository.Meta::getSessionId, m -> m));
        Map<Long, long[]> counts = new HashMap<>();   // [present, enrolled]
        for (AttendanceRepository.SessionStatusCount c : attendance.countBySessions(ids)) {
            long[] v = counts.computeIfAbsent(c.getSessionId(), k -> new long[2]);
            v[1] += c.getCnt();
            if (c.getStatus() == AttendanceStatus.PRESENT || c.getStatus() == AttendanceStatus.LATE) v[0] += c.getCnt();
        }
        List<SheetDto> out = new ArrayList<>();
        for (ClassSession s : found) {
            long[] v = counts.getOrDefault(s.getId(), new long[2]);
            AttendanceExportRepository.Meta m = meta.get(s.getId());
            out.add(toDto(s, v[0], v[1], m == null ? null : m.getExportedAt(), m == null ? null : m.getFileName()));
        }
        return out;
    }

    // ------------------------------------------------------------------ workbook content
    private XlsxWriter.Sheet attendanceSheet(ClassSession s, List<Attendance> rows, Instant exportedAt) {
        long present = 0, late = 0, excused = 0, absent = 0;
        for (Attendance a : rows) {
            switch (a.getStatus()) {
                case PRESENT -> present++;
                case LATE -> late++;
                case EXCUSED -> excused++;
                case ABSENT -> absent++;
            }
        }
        long counted = present + late + absent;
        Classroom c = s.getClassroom();
        XlsxWriter.Sheet sh = new XlsxWriter.Sheet("Attendance").widths(14, 30, 14, 12, 14, 18);
        sh.row(text("Attendance sheet", TITLE));
        sh.row(text("Class", LABEL), text((c.getCode() + " " + c.getSection()).trim() + " - " + c.getName(), DEFAULT));
        sh.row(text("Term", LABEL), text(c.getTerm(), DEFAULT));
        sh.row(text("Teacher", LABEL), text(s.getTeacher().getName(), DEFAULT));
        sh.row(text("Session", LABEL), text(when(s.getStartsAt()) + " to " + when(s.getEndsAt()), DEFAULT));
        sh.row(text("Session status", LABEL), text(s.getStatus() == SessionStatus.FINALIZED ? "Finalized" : "Open (not finalized yet)", DEFAULT));
        sh.row(text("Exported at", LABEL), text(when(exportedAt) + " (" + zone() + ")", DEFAULT));
        sh.blank();
        sh.row(text("Enrolled", HEADER), text("Present", HEADER), text("Late", HEADER), text("Excused", HEADER), text("Absent", HEADER), text("Attendance %", HEADER));
        sh.row(number(rows.size(), CELL), number(present, CELL), number(late, CELL), number(excused, CELL), number(absent, CELL),
                counted == 0 ? text("-", CELL) : number(Math.round((present + late) * 1000.0 / counted) / 10.0, CELL));
        sh.blank();
        sh.row(text("Roll no", HEADER), text("Name", HEADER), text("Status", HEADER), text("Match %", HEADER), text("Marked by", HEADER), text("Time marked", HEADER));
        sh.freezeAfterRow(sh.rowCount());
        for (Attendance a : rows) {
            Student st = a.getStudent();
            sh.row(text(st.getRollNo(), CELL), text(st.getName(), CELL), text(a.getStatus().name(), statusStyle(a.getStatus())),
                    a.getScore() == null ? text("", CELL) : number(Math.round(a.getScore() * 100), CELL),
                    text(a.getSource() == AttendanceSource.MANUAL ? "Teacher" : "Face recognition", CELL),
                    text(when(a.getMarkedAt()), CELL));
        }
        return sh;
    }

    private XlsxWriter.Sheet changesSheet(List<AttendanceAudit> changes) {
        XlsxWriter.Sheet sh = new XlsxWriter.Sheet("Manual changes").widths(18, 12, 26, 22, 12, 12, 50);
        sh.row(text("When", HEADER), text("Roll no", HEADER), text("Student", HEADER), text("Changed by", HEADER), text("From", HEADER), text("To", HEADER), text("Reason", HEADER));
        if (changes.isEmpty()) sh.row(text("No manual changes were made.", DEFAULT));
        for (AttendanceAudit a : changes) {
            Student st = a.getAttendance().getStudent();
            sh.row(text(when(a.getChangedAt()), CELL), text(st.getRollNo(), CELL), text(st.getName(), CELL), text(a.getChangedBy().getName(), CELL),
                    text(a.getOldStatus().name(), statusStyle(a.getOldStatus())), text(a.getNewStatus().name(), statusStyle(a.getNewStatus())), text(a.getReason(), CELL));
        }
        return sh;
    }

    private static int statusStyle(AttendanceStatus s) {
        return switch (s) { case PRESENT -> PRESENT; case ABSENT -> ABSENT; case LATE -> LATE; case EXCUSED -> EXCUSED; };
    }

    private String fileName(ClassSession s) {
        String code = s.getClassroom().getCode().replaceAll("[^A-Za-z0-9_-]", "_");
        return "attendance-" + code + "-" + DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm").format(s.getStartsAt().atZone(zone())) + ".xlsx";
    }

    private SheetDto toDto(ClassSession s, long present, long enrolled, Instant savedAt, String fileName) {
        Classroom c = s.getClassroom();
        return new SheetDto(s.getId(), c.getId(), c.getCode(), c.getName(), c.getSection(), s.getStartsAt(), s.getEndsAt(),
                s.getStatus(), present, enrolled, savedAt, fileName);
    }
}
