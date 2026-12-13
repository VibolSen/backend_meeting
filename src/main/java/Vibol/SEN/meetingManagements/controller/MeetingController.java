package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.MeetingCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingResponse;
import Vibol.SEN.meetingManagements.dto.MeetingUpdateRequest;
import Vibol.SEN.meetingManagements.model.enums.AttendeeResponseStatus;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.service.MeetingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/meetings")
@RequiredArgsConstructor
public class MeetingController {

    private final MeetingService meetingService;
    private final Vibol.SEN.meetingManagements.service.RecurringMeetingService recurringMeetingService;

    @GetMapping
    public ResponseEntity<List<MeetingResponse>> getAllMeetings() {
        return ResponseEntity.ok(meetingService.getAllMeetings());
    }

    @GetMapping("/{id}")
    public ResponseEntity<MeetingResponse> getMeetingById(@PathVariable Long id) {
        return ResponseEntity.ok(meetingService.getMeetingById(id));
    }

    @GetMapping("/organizer/{organizerId}")
    public ResponseEntity<List<MeetingResponse>> getMeetingsByOrganizer(@PathVariable Long organizerId) {
        return ResponseEntity.ok(meetingService.getMeetingsByOrganizer(organizerId));
    }

    @GetMapping("/status/{status}")
    public ResponseEntity<List<MeetingResponse>> getMeetingsByStatus(@PathVariable MeetingStatus status) {
        return ResponseEntity.ok(meetingService.getMeetingsByStatus(status));
    }

    @GetMapping("/calendar")
    public ResponseEntity<List<MeetingResponse>> getMeetingsForCalendar(
            @RequestParam(required = false) Long roomId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end) {
        return ResponseEntity.ok(meetingService.getMeetingsForCalendar(roomId, start, end));
    }

    @PostMapping
    public ResponseEntity<MeetingResponse> createMeeting(@Valid @RequestBody MeetingCreateRequest request) {
        return new ResponseEntity<>(meetingService.createMeeting(request), HttpStatus.CREATED);
    }

    @PostMapping("/recurring/preview")
    public ResponseEntity<Vibol.SEN.meetingManagements.dto.RecurringPreviewResponse> previewRecurrence(
            @Valid @RequestBody Vibol.SEN.meetingManagements.dto.RecurringMeetingRequest request) {
        return ResponseEntity.ok(recurringMeetingService.previewRecurrence(request));
    }

    @PostMapping("/recurring")
    public ResponseEntity<List<MeetingResponse>> createRecurringMeeting(
            @Valid @RequestBody Vibol.SEN.meetingManagements.dto.RecurringMeetingRequest request) {
        return new ResponseEntity<>(recurringMeetingService.createRecurringSeries(request), HttpStatus.CREATED);
    }

    @GetMapping("/recurring/{seriesId}")
    public ResponseEntity<List<MeetingResponse>> getRecurringSeries(@PathVariable Long seriesId) {
        return ResponseEntity.ok(recurringMeetingService.getSeriesMeetings(seriesId));
    }

    @PatchMapping("/recurring/{seriesId}/cancel")
    public ResponseEntity<List<MeetingResponse>> cancelRecurringSeries(
            @PathVariable Long seriesId,
            @RequestParam(defaultValue = "true") boolean futureOnly,
            @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(recurringMeetingService.cancelRecurringSeries(seriesId, futureOnly, reason));
    }

    @PutMapping("/{id}")
    public ResponseEntity<MeetingResponse> updateMeeting(@PathVariable Long id, @Valid @RequestBody MeetingUpdateRequest request) {
        return ResponseEntity.ok(meetingService.updateMeeting(id, request));
    }

    @PatchMapping("/{id}/approve")
    public ResponseEntity<MeetingResponse> approveMeeting(
            @PathVariable Long id,
            @RequestParam(required = false) String comments) {
        return ResponseEntity.ok(meetingService.approveMeeting(id, comments));
    }

    @PatchMapping("/{id}/reject")
    public ResponseEntity<MeetingResponse> rejectMeeting(
            @PathVariable Long id,
            @RequestParam(required = false) String comments) {
        return ResponseEntity.ok(meetingService.rejectMeeting(id, comments));
    }

    @GetMapping("/{id}/approvals")
    public ResponseEntity<List<Vibol.SEN.meetingManagements.dto.ApprovalResponse>> getMeetingApprovals(@PathVariable Long id) {
        return ResponseEntity.ok(meetingService.getApprovalHistory(id));
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<MeetingResponse> cancelMeeting(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(meetingService.cancelMeeting(id, reason));
    }

    @PatchMapping("/{id}/attendee/{userId}/rsvp")
    public ResponseEntity<Void> updateAttendeeRsvp(
            @PathVariable Long id,
            @PathVariable Long userId,
            @RequestParam AttendeeResponseStatus status) {
        meetingService.updateAttendeeStatus(id, userId, status);
        return ResponseEntity.ok().build();
    }

    @PatchMapping("/{id}/check-in")
    public ResponseEntity<MeetingResponse> checkInMeeting(@PathVariable Long id) {
        return ResponseEntity.ok(meetingService.checkInMeeting(id));
    }

    @PatchMapping("/{id}/end-early")
    public ResponseEntity<MeetingResponse> endMeetingEarly(@PathVariable Long id) {
        return ResponseEntity.ok(meetingService.endMeetingEarly(id));
    }
}
