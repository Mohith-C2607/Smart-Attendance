package com.attendance.service;

import static com.attendance.dto.Dtos.*;

import com.attendance.config.AppProperties;
import com.attendance.exception.ApiException;
import com.attendance.model.*;
import com.attendance.repository.*;
import com.attendance.security.AuthUser;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * API-08. The database transaction is split around the AI call so no connection is held while the
 * recognition service works (up to 30 s). The image is only in memory and is never stored (FR-ATT-11).
 */
@Service
public class ScanService {
    private record Roster(String rollNo, String name) {}
    private record Prepared(Map<Long, Roster> roster, List<AiClient.Candidate> candidates, Double threshold,
                            int skippedOutdated, int withoutTemplate) {}

    private final ClassroomRepository classes;
    private final FaceTemplateRepository templates;
    private final AttendanceRepository attendance;
    private final DetectionRepository detections;
    private final ClassSessionRepository sessions;
    private final StudentRepository students;
    private final AccessService access;
    private final TemplateCrypto crypto;
    private final AiClient ai;
    private final SessionEvents events;
    private final TransactionTemplate readTx;
    private final TransactionTemplate writeTx;

    public ScanService(ClassroomRepository classes, FaceTemplateRepository templates, AttendanceRepository attendance,
                       DetectionRepository detections, ClassSessionRepository sessions, StudentRepository students,
                       AccessService access, TemplateCrypto crypto, AiClient ai, SessionEvents events,
                       PlatformTransactionManager tm, AppProperties props) {
        this.classes = classes; this.templates = templates; this.attendance = attendance; this.detections = detections;
        this.sessions = sessions; this.students = students; this.access = access; this.crypto = crypto;
        this.ai = ai; this.events = events;
        this.readTx = new TransactionTemplate(tm);
        this.readTx.setReadOnly(true);
        this.writeTx = new TransactionTemplate(tm);
    }

    public ScanResult scan(AuthUser user, Long sessionId, MultipartFile image, boolean live) {
        ImageValidator.require(image);
        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Image could not be read.");
        }

        Prepared prep = readTx.execute(s -> prepare(user, sessionId));
        AiClient.RecognizeResult rec = ai.recognize(bytes, prep.candidates(), prep.threshold());   // NFR-REL-01: 503 if down
        ScanResult result = writeTx.execute(s -> apply(sessionId, prep, rec, live));
        events.publish(sessionId, SessionStatus.OPEN);
        return result;
    }

    /** Fast box-only call for the live view. Reads nothing but the session, writes nothing. */
    public DetectResponse detect(AuthUser user, Long sessionId, MultipartFile image) {
        ImageValidator.require(image);
        byte[] bytes;
        try {
            bytes = image.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Image could not be read.");
        }
        readTx.execute(s -> {
            ClassSession session = access.requireSessionOwner(user, sessionId);
            if (session.getStatus() != SessionStatus.OPEN)
                throw ApiException.conflict("This session is finalized.", "SESSION_FINALIZED");
            return null;
        });
        AiClient.DetectResult r = ai.detect(bytes);
        return new DetectResponse(r.faces().stream().map(f -> new Box(f.box().x(), f.box().y(), f.box().w(), f.box().h())).toList(),
                r.imageWidth(), r.imageHeight(), r.processingMs());
    }

    private Prepared prepare(AuthUser user, Long sessionId) {
        ClassSession session = access.requireSessionOwner(user, sessionId);
        if (session.getStatus() != SessionStatus.OPEN)
            throw ApiException.conflict("This session is finalized; use manual override to change it.", "SESSION_FINALIZED");

        Long classId = session.getClassroom().getId();
        List<Student> enrolled = classes.findActiveStudents(classId);
        Map<Long, Roster> roster = enrolled.stream().collect(Collectors.toMap(Student::getId,
                s -> new Roster(s.getRollNo(), s.getName()), (a, b) -> a, LinkedHashMap::new));

        String current = ai.modelVersion();
        List<AiClient.Candidate> candidates = new ArrayList<>();
        int outdated = 0;
        if (!roster.isEmpty()) {
            for (FaceTemplate t : templates.findByStudentIdIn(roster.keySet())) {
                if (current != null && !current.equals(t.getModelVersion())) {   // NFR-MNT-03: needs re-enrollment
                    outdated++;
                    continue;
                }
                Long sid = t.getStudent().getId();
                candidates.add(new AiClient.Candidate(sid, crypto.decrypt(t.getTemplate(), sid)));
            }
        }
        int withoutTemplate = roster.size() - candidates.size() - outdated;
        return new Prepared(roster, candidates, session.getClassroom().getMatchThreshold(), outdated, withoutTemplate);
    }

    private ScanResult apply(Long sessionId, Prepared prep, AiClient.RecognizeResult rec, boolean live) {
        ClassSession session = sessions.findById(sessionId).orElseThrow(() -> ApiException.notFound("Session not found."));
        if (session.getStatus() != SessionStatus.OPEN)
            throw ApiException.conflict("This session was finalized while the scan was running.", "SESSION_FINALIZED");

        Set<Long> known = prep.candidates().stream().map(AiClient.Candidate::studentId).collect(Collectors.toSet());
        Map<Long, Attendance> rows = attendance.findBySession(sessionId).stream()
                .collect(Collectors.toMap(a -> a.getStudent().getId(), a -> a));
        Instant now = Instant.now();
        List<Detection> toSave = new ArrayList<>();
        if (live) detections.deleteLive(sessionId);
        Set<Long> confirmed = new HashSet<>();
        List<ScanFace> out = new ArrayList<>();

        for (AiClient.AiFace f : rec.faces()) {
            Long sid = f.studentId() != null && known.contains(f.studentId()) ? f.studentId() : null;
            boolean matched = f.matched() && sid != null;
            boolean flagged = f.flagged() && sid != null;

            if (matched) {
                Attendance row = rows.get(sid);
                if (row == null) {   // student joined the class after the session was created
                    row = new Attendance();
                    row.setSession(session);
                    row.setStudent(students.getReferenceById(sid));
                    rows.put(sid, row);
                }
                markPresent(row, f.score(), now);
                attendance.save(row);
                confirmed.add(sid);
            }

            Detection d = new Detection();
            d.setSessionId(sessionId);
            d.setSource(live ? "LIVE" : "PHOTO");
            d.setStudentId(matched || flagged ? sid : null);
            d.setScore(f.score());
            d.setMatched(matched);
            d.setFlagged(flagged);
            d.setFlagReason(flagged ? f.flagReason() : null);
            d.setBoxX(f.box().x()); d.setBoxY(f.box().y()); d.setBoxW(f.box().w()); d.setBoxH(f.box().h());
            d.setImageW(rec.imageWidth()); d.setImageH(rec.imageHeight());
            toSave.add(d);

            Roster r = (matched || flagged) ? prep.roster().get(sid) : null;
            out.add(new ScanFace(new Box(f.box().x(), f.box().y(), f.box().w(), f.box().h()),
                    r == null ? null : sid, r == null ? null : r.rollNo(), r == null ? null : r.name(),
                    f.score(), matched, flagged, flagged ? f.flagReason() : null));
        }
        confirmed.forEach((sid) -> detections.deleteOpenSuggestions(sessionId, sid));
        detections.saveAll(toSave);
        attendance.flush();

        return new ScanResult(out, rec.imageWidth(), rec.imageHeight(), events.present(sessionId),
                attendance.countBySessionId(sessionId), rec.processingMs(), prep.skippedOutdated(), prep.withoutTemplate());
    }

    /** FR-ATT-06: one row per student; keep the highest score and earliest time. Manual edits always win. */
    private static void markPresent(Attendance row, double score, Instant now) {
        if (row.getSource() == AttendanceSource.MANUAL) return;
        if (row.getStatus() != AttendanceStatus.PRESENT) {
            row.setStatus(AttendanceStatus.PRESENT);
            row.setMarkedAt(now);
            row.setScore(score);
        } else {
            if (row.getScore() == null || score > row.getScore()) row.setScore(score);
            if (row.getMarkedAt() == null) row.setMarkedAt(now);
        }
        row.setSource(AttendanceSource.AUTO);
    }
}
