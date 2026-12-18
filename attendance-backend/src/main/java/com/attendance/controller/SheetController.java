package com.attendance.controller;

import static com.attendance.dto.Dtos.SheetDto;

import com.attendance.security.AuthUser;
import com.attendance.service.ExportService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Saved Excel attendance sheets: list for the dashboard, create or update, download. */
@RestController
@RequestMapping("/api/sheets")
@RequiredArgsConstructor
public class SheetController {
    private static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private final ExportService exports;

    @GetMapping
    public List<SheetDto> list(@AuthenticationPrincipal AuthUser user) {
        return exports.list(user);
    }

    @PostMapping("/session/{sessionId}")
    public SheetDto export(@AuthenticationPrincipal AuthUser user, @PathVariable Long sessionId) {
        return exports.export(user, sessionId);
    }

    @GetMapping("/session/{sessionId}/file")
    public ResponseEntity<byte[]> file(@AuthenticationPrincipal AuthUser user, @PathVariable Long sessionId) {
        ExportService.ExportFile f = exports.file(user, sessionId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(f.fileName()).build().toString())
                .contentType(XLSX).body(f.content());
    }
}
