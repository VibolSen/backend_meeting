package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.NotificationResponse;
import Vibol.SEN.meetingManagements.model.enums.NotificationStatus;
import Vibol.SEN.meetingManagements.service.DailyDigestAndEscalationScheduler;
import Vibol.SEN.meetingManagements.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;
    private final DailyDigestAndEscalationScheduler digestAndEscalationScheduler;

    @GetMapping("/user/{userId}")
    public ResponseEntity<List<NotificationResponse>> getUserNotifications(@PathVariable Long userId) {
        return ResponseEntity.ok(notificationService.getUserNotifications(userId));
    }

    @PatchMapping("/{id}/status")
    public ResponseEntity<Void> updateStatus(@PathVariable Long id, @RequestParam NotificationStatus status) {
        notificationService.markNotificationStatus(id, status);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/user/{userId}/read-all")
    public ResponseEntity<Void> markAllAsRead(@PathVariable Long userId) {
        notificationService.markAllAsRead(userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/digest/run")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> triggerDailyDigest() {
        return ResponseEntity.ok(digestAndEscalationScheduler.runDailyAgendaDigests(true));
    }

    @PostMapping("/escalations/run")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> triggerEscalationChecks() {
        return ResponseEntity.ok(digestAndEscalationScheduler.runEscalationChecks());
    }
}
