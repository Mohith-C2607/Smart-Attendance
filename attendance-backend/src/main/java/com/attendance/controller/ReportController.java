package com.attendance.controller;

import static com.attendance.dto.Dtos.*;

import com.attendance.exception.ApiException;
import com.attendance.security.AuthUser;
import com.attendance.service.ReportExporter;
import com.attendance.service.ReportService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** API-12 and FR-REP-04 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {
    private final ReportService reports;
    private final ReportExporter exporter;

    @GetMapping("/classes/{id}")
    public ResponseEntity<?> classReport(@AuthenticationPrincipal AuthUser user, @PathVariable Long id,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                         @RequestParam(required = false) Double min,
                                         @RequestParam(defaultValue = "json") String format) {
        ClassReport report = reports.classReport(user, id, from, to, min);
        String base = "attendance-" + report.classCode().replaceAll("[^A-Za-z0-9_-]", "_") + "-" + report.from() + "-" + report.to();
        return switch (format.toLowerCase()) {
            case "json" -> ResponseEntity.ok(report);
            case "csv" -> download(exporter.csv(report), new MediaType("text", "csv", StandardCharsets.UTF_8), base + ".csv");
            case "pdf" -> download(exporter.pdf(report), MediaType.APPLICATION_PDF, base + ".pdf");
            default -> throw ApiException.badRequest("format must be json, csv or pdf.");
        };
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public Dashboard dashboard() {
        return reports.dashboard();
    }

    private static ResponseEntity<byte[]> download(byte[] body, MediaType type, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(filename).build().toString())
                .contentType(type).body(body);
    }
}
