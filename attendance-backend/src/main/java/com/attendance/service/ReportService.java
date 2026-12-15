package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.config.AppProperties;
import com.attendance.model.*;
import com.attendance.repository.*;
import com.attendance.security.AuthUser;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Percentage = (PRESENT + LATE) / (PRESENT + LATE + ABSENT) over FINALIZED sessions in range.
 * EXCUSED sessions are left out of the denominator.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {
    private final AccessService access;
    private final ClassroomRepository classes;
    private final ClassSessionRepository sessions;
    private final AttendanceRepository attendance;
    private final StudentRepository students;
    private final FaceTemplateRepository templates;
    private final AppProperties props;

    private ZoneId zone() { return ZoneId.of(props.timeZone()); }

    public ClassReport classReport(AuthUser user, Long classId, LocalDate from, LocalDate to, Double minOverride) {
        Classroom c = access.requireClassAccess(user, classId);
        LocalDate end = to != null ? to : LocalDate.now(zone());
        LocalDate start = from != null ? from : end.minusDays(30);
        if (start.isAfter(end)) throw com.attendance.exception.ApiException.badRequest("'from' must not be after 'to'.");
        double min = minOverride != null ? minOverride : props.report().minPercentage();

        Instant a = start.atStartOfDay(zone()).toInstant();
        Instant b = end.plusDays(1).atStartOfDay(zone()).toInstant();
        long sessionCount = sessions.countInRange(classId, SessionStatus.FINALIZED, a, b);

        Map<Long, EnumMap<AttendanceStatus, Long>> counts = new HashMap<>();
        for (AttendanceRepository.StatusCount sc : attendance.countByStudentAndStatus(classId, SessionStatus.FINALIZED, a, b))
            counts.computeIfAbsent(sc.getStudentId(), k -> new EnumMap<>(AttendanceStatus.class)).put(sc.getStatus(), sc.getCnt());

        Map<Long, Student> people = new LinkedHashMap<>();
        for (Student s : classes.findActiveStudents(classId)) people.put(s.getId(), s);
        List<Long> missing = counts.keySet().stream().filter(id -> !people.containsKey(id)).toList();
        if (!missing.isEmpty()) students.findAllById(missing).forEach(s -> people.put(s.getId(), s));

        List<ReportRow> rows = people.values().stream().map(s -> {
            EnumMap<AttendanceStatus, Long> m = counts.getOrDefault(s.getId(), new EnumMap<>(AttendanceStatus.class));
            long present = m.getOrDefault(AttendanceStatus.PRESENT, 0L), late = m.getOrDefault(AttendanceStatus.LATE, 0L);
            long absent = m.getOrDefault(AttendanceStatus.ABSENT, 0L), excused = m.getOrDefault(AttendanceStatus.EXCUSED, 0L);
            long counted = present + late + absent;
            Double pct = counted == 0 ? null : Math.round((present + late) * 1000.0 / counted) / 10.0;
            return new ReportRow(s.getId(), s.getRollNo(), s.getName(), present, late, excused, absent, counted, pct,
                    pct != null && pct < min);
        }).sorted(Comparator.comparing(ReportRow::rollNo, String.CASE_INSENSITIVE_ORDER)).toList();

        return new ClassReport(c.getId(), c.getCode(), c.getName(), start, end, sessionCount, min, rows);
    }

    /** FR-REP-04 */
    public Dashboard dashboard() {
        ZoneId z = zone();
        LocalDate today = LocalDate.now(z);
        Instant dayStart = today.atStartOfDay(z).toInstant();
        Instant dayEnd = today.plusDays(1).atStartOfDay(z).toInstant();
        Instant from = today.minusDays(30).atStartOfDay(z).toInstant();
        long attended = attendance.countInRange(SessionStatus.FINALIZED, from, dayEnd,
                List.of(AttendanceStatus.PRESENT, AttendanceStatus.LATE));
        long counted = attendance.countInRange(SessionStatus.FINALIZED, from, dayEnd,
                List.of(AttendanceStatus.PRESENT, AttendanceStatus.LATE, AttendanceStatus.ABSENT));
        Double avg = counted == 0 ? null : Math.round(attended * 1000.0 / counted) / 10.0;
        return new Dashboard(classes.countByArchivedFalse(), templates.countActive(),
                sessions.countStartingBetween(dayStart, dayEnd), avg);
    }
}
