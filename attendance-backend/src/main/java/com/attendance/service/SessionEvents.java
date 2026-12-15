package com.attendance.service;

import static com.attendance.dto.Dtos.SessionUpdate;

import com.attendance.model.AttendanceStatus;
import com.attendance.model.SessionStatus;
import com.attendance.repository.AttendanceRepository;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** FR-AR-03: pushes the live present/enrolled count to /topic/sessions/{id}. */
@Component
@RequiredArgsConstructor
public class SessionEvents {
    public static final List<AttendanceStatus> COUNTED_PRESENT = List.of(AttendanceStatus.PRESENT, AttendanceStatus.LATE);
    private final AttendanceRepository attendance;
    private final SimpMessagingTemplate broker;

    public void publish(Long sessionId, SessionStatus status) {
        broker.convertAndSend("/topic/sessions/" + sessionId,
                new SessionUpdate(sessionId, present(sessionId), attendance.countBySessionId(sessionId), status, Instant.now()));
    }

    public long present(Long sessionId) {
        return attendance.countBySessionIdAndStatusIn(sessionId, COUNTED_PRESENT);
    }
}
