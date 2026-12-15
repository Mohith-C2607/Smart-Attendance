package com.attendance.service;

import com.attendance.exception.ApiException;
import com.attendance.model.ClassSession;
import com.attendance.model.Classroom;
import com.attendance.repository.ClassSessionRepository;
import com.attendance.repository.ClassroomRepository;
import com.attendance.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Object-level authorization (FR-AUTH-06, NFR-SEC-08): roles alone are never enough. */
@Service
@RequiredArgsConstructor
public class AccessService {
    private final ClassroomRepository classes;
    private final ClassSessionRepository sessions;

    public Classroom requireClassAccess(AuthUser user, Long classId) {
        Classroom c = classes.findById(classId).orElseThrow(() -> ApiException.notFound("Class not found."));
        if (!user.isAdmin() && !classes.existsByIdAndTeachers_Id(classId, user.id()))
            throw ApiException.forbidden("You are not assigned to this class.");
        return c;
    }

    public ClassSession requireSessionView(AuthUser user, Long sessionId) {
        ClassSession s = sessions.findDetailById(sessionId).orElseThrow(() -> ApiException.notFound("Session not found."));
        requireClassAccess(user, s.getClassroom().getId());
        return s;
    }

    /** Owner = the Teacher who created the session, or any Admin. */
    public ClassSession requireSessionOwner(AuthUser user, Long sessionId) {
        ClassSession s = requireSessionView(user, sessionId);
        if (!user.isAdmin() && !s.getTeacher().getId().equals(user.id()))
            throw ApiException.forbidden("Only the Teacher who created this session can change it.");
        return s;
    }

    public boolean canViewSession(AuthUser user, Long sessionId) {
        try {
            requireSessionView(user, sessionId);
            return true;
        } catch (ApiException e) {
            return false;
        }
    }
}
