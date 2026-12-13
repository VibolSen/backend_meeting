package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.SmartSchedulingDTOs.*;
import Vibol.SEN.meetingManagements.service.SmartSchedulingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class SmartSchedulingController {

    private final SmartSchedulingService smartSchedulingService;

    @PostMapping("/scheduling/find-a-time")
    public ResponseEntity<List<SuggestedSlotDTO>> findATime(@Valid @RequestBody FindTimeRequest request) {
        return ResponseEntity.ok(smartSchedulingService.findAvailableSlots(request));
    }

    @GetMapping("/blackouts")
    public ResponseEntity<List<BlackoutDateDTO>> getBlackouts() {
        return ResponseEntity.ok(smartSchedulingService.getAllBlackouts());
    }

    @PostMapping("/blackouts")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<BlackoutDateDTO> createBlackout(@Valid @RequestBody BlackoutDateDTO request) {
        return new ResponseEntity<>(smartSchedulingService.createBlackout(request), HttpStatus.CREATED);
    }

    @DeleteMapping("/blackouts/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteBlackout(@PathVariable Long id) {
        smartSchedulingService.deleteBlackout(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/waitlist")
    public ResponseEntity<List<WaitlistResponse>> getWaitlist() {
        return ResponseEntity.ok(smartSchedulingService.getWaitlist());
    }

    @PostMapping("/waitlist")
    public ResponseEntity<WaitlistResponse> joinWaitlist(@Valid @RequestBody WaitlistRequest request) {
        return new ResponseEntity<>(smartSchedulingService.joinWaitlist(request), HttpStatus.CREATED);
    }

    @DeleteMapping("/waitlist/{id}")
    public ResponseEntity<Void> cancelWaitlist(@PathVariable Long id) {
        smartSchedulingService.cancelWaitlist(id);
        return ResponseEntity.noContent().build();
    }
}
