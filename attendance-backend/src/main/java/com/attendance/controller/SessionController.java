package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.security.AuthUser;
import com.attendance.service.ScanService;
import com.attendance.service.SessionService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** API-07, API-08, API-09, API-11 */
@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class SessionController {
    private final SessionService sessions;
    private final ScanService scans;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SessionDto create(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody SessionRequest req) {
        return sessions.create(user, req);
    }

    @GetMapping
    public List<SessionDto> list(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) Long classId) {
        return sessions.list(user, classId);
    }

    @GetMapping("/{id}")
    public SessionDetail get(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return sessions.detail(user, id);
    }

    @PostMapping(value = "/{id}/scan", consumes = "multipart/form-data")
    public ScanResult scan(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestPart("image") MultipartFile image,
                           @RequestParam(defaultValue = "false") boolean live) {
        return scans.scan(user, id, image, live);
    }

    @PostMapping(value = "/{id}/detect", consumes = "multipart/form-data")
    public DetectResponse detect(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @RequestPart("image") MultipartFile image) {
        return scans.detect(user, id, image);
    }

    @PostMapping("/{id}/finalize")
    public SessionDto finalizeSession(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return sessions.finalizeSession(user, id);
    }

    @DeleteMapping("/{id}/review/{detectionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void dismissReview(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @PathVariable Long detectionId) {
        sessions.dismissReview(user, id, detectionId);
    }

    @GetMapping("/{id}/audit")
    public List<AuditDto> audit(@AuthenticationPrincipal AuthUser user, @PathVariable Long id) {
        return sessions.audit(user, id);
    }
}
