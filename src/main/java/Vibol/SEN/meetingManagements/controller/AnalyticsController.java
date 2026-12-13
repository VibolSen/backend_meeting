package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.AnalyticsSummaryResponse;
import Vibol.SEN.meetingManagements.dto.EnterpriseDTOs.*;
import Vibol.SEN.meetingManagements.model.ScheduledReport;
import Vibol.SEN.meetingManagements.service.AnalyticsService;
import Vibol.SEN.meetingManagements.service.EnterpriseAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final EnterpriseAnalyticsService enterpriseAnalyticsService;

    @GetMapping
    public ResponseEntity<AnalyticsSummaryResponse> getAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ResponseEntity.ok(analyticsService.getAnalyticsSummary(start, end));
    }

    @GetMapping("/cost-chargeback")
    public ResponseEntity<CostChargebackReportDTO> getCostChargeback(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ResponseEntity.ok(enterpriseAnalyticsService.getCostChargebackReport(start, end));
    }

    @GetMapping("/meeting-load")
    public ResponseEntity<List<EmployeeMeetingLoadDTO>> getMeetingLoad(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ResponseEntity.ok(enterpriseAnalyticsService.getEmployeeMeetingLoad(start, end));
    }

    @GetMapping(value = "/export-csv", produces = "text/csv")
    public ResponseEntity<String> exportChargebackCsv(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        String csv = enterpriseAnalyticsService.exportCostChargebackCsv(start, end);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=chargeback-report.csv")
                .contentType(MediaType.parseMediaType("text/csv; charset=utf-8"))
                .body(csv);
    }

    @GetMapping("/scheduled-reports")
    public ResponseEntity<List<ScheduledReport>> getScheduledReports() {
        return ResponseEntity.ok(enterpriseAnalyticsService.getAllScheduledReports());
    }

    @PostMapping("/scheduled-reports")
    public ResponseEntity<ScheduledReport> createScheduledReport(@RequestBody ScheduledReport req) {
        return new ResponseEntity<>(enterpriseAnalyticsService.createScheduledReport(req), HttpStatus.CREATED);
    }

    @PostMapping("/scheduled-reports/{id}/run")
    public ResponseEntity<ScheduledReport> runScheduledReport(@PathVariable Long id) {
        return ResponseEntity.ok(enterpriseAnalyticsService.runScheduledReport(id));
    }

    @DeleteMapping("/scheduled-reports/{id}")
    public ResponseEntity<Void> deleteScheduledReport(@PathVariable Long id) {
        enterpriseAnalyticsService.deleteScheduledReport(id);
        return ResponseEntity.noContent().build();
    }
}
