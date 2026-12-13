package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.EnterpriseDTOs.*;
import Vibol.SEN.meetingManagements.model.WebhookEndpoint;
import Vibol.SEN.meetingManagements.service.EventsVisitorsDeveloperService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class EventsVisitorsDeveloperController {

    private final EventsVisitorsDeveloperService service;

    // ---- MULTI-ROOM EVENTS ----
    @GetMapping("/events")
    public ResponseEntity<List<Map<String, Object>>> getEvents() {
        return ResponseEntity.ok(service.getAllEvents());
    }

    @PostMapping("/events/multi-room")
    @PreAuthorize("hasAnyRole('ADMIN', 'ORGANIZER')")
    public ResponseEntity<Map<String, Object>> createMultiRoomEvent(@RequestBody MultiRoomEventRequest req) {
        return new ResponseEntity<>(service.createMultiRoomEvent(req), HttpStatus.CREATED);
    }

    // ---- VISITORS & EMERGENCY HEADCOUNT ----
    @GetMapping("/visitors")
    public ResponseEntity<List<VisitorPassDTO>> getVisitors() {
        return ResponseEntity.ok(service.getVisitors());
    }

    @PostMapping("/visitors")
    public ResponseEntity<VisitorPassDTO> createVisitor(@RequestBody VisitorCreateRequest req) {
        return new ResponseEntity<>(service.createVisitorPass(req), HttpStatus.CREATED);
    }

    @PatchMapping("/visitors/{id}/check-in")
    public ResponseEntity<VisitorPassDTO> checkInVisitor(
            @PathVariable Long id,
            @RequestParam(defaultValue = "true") boolean ndaAccepted) {
        return ResponseEntity.ok(service.checkInVisitor(id, ndaAccepted));
    }

    @PatchMapping("/visitors/{id}/check-out")
    public ResponseEntity<VisitorPassDTO> checkOutVisitor(@PathVariable Long id) {
        return ResponseEntity.ok(service.checkOutVisitor(id));
    }

    @GetMapping("/visitors/emergency-headcount")
    public ResponseEntity<Map<String, Object>> getEmergencyHeadcount() {
        return ResponseEntity.ok(service.getEmergencyHeadcount());
    }

    // ---- PUBLIC API KEYS & WEBHOOKS (ADMIN ONLY) ----
    @GetMapping("/developer/api-keys")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<Map<String, Object>>> getApiKeys() {
        return ResponseEntity.ok(service.getApiKeys());
    }

    @PostMapping("/developer/api-keys")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Map<String, Object>> createApiKey(@RequestBody Map<String, String> body) {
        return new ResponseEntity<>(
                service.createApiKey(body.get("name"), body.get("scopes")),
                HttpStatus.CREATED
        );
    }

    @DeleteMapping("/developer/api-keys/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteApiKey(@PathVariable Long id) {
        service.deleteApiKey(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/developer/webhooks")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<WebhookEndpoint>> getWebhooks() {
        return ResponseEntity.ok(service.getWebhooks());
    }

    @PostMapping("/developer/webhooks")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<WebhookEndpoint> createWebhook(@RequestBody WebhookEndpoint req) {
        return new ResponseEntity<>(service.createWebhook(req), HttpStatus.CREATED);
    }

    @PostMapping("/developer/webhooks/{id}/test")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<WebhookEndpoint> testWebhook(@PathVariable Long id) {
        return ResponseEntity.ok(service.testWebhook(id));
    }

    @DeleteMapping("/developer/webhooks/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteWebhook(@PathVariable Long id) {
        service.deleteWebhook(id);
        return ResponseEntity.noContent().build();
    }
}
