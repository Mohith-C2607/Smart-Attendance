package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.security.AuthUser;
import com.attendance.service.AttendanceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** API-10 */
@RestController
@RequestMapping("/api/attendance")
@RequiredArgsConstructor
public class AttendanceController {
    private final AttendanceService attendance;

    @PatchMapping("/{id}")
    public AttendanceRow override(@AuthenticationPrincipal AuthUser user, @PathVariable Long id, @Valid @RequestBody AttendanceUpdate req) {
        return attendance.override(user, id, req);
    }
}
