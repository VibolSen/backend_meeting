package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.CollaborationDTOs.*;
import Vibol.SEN.meetingManagements.service.CollaborationService;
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
public class CollaborationController {

    private final CollaborationService collaborationService;

    // ---- TEMPLATES ----
    @GetMapping("/templates")
    public ResponseEntity<List<MeetingTemplateDTO>> getAllTemplates() {
        return ResponseEntity.ok(collaborationService.getAllTemplates());
    }

    @PostMapping("/templates")
    @PreAuthorize("hasAnyRole('ADMIN', 'ORGANIZER')")
    public ResponseEntity<MeetingTemplateDTO> createTemplate(@Valid @RequestBody MeetingTemplateDTO request) {
        return new ResponseEntity<>(collaborationService.createTemplate(request), HttpStatus.CREATED);
    }

    @DeleteMapping("/templates/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteTemplate(@PathVariable Long id) {
        collaborationService.deleteTemplate(id);
        return ResponseEntity.noContent().build();
    }

    // ---- TIME-BOXED AGENDA ----
    @GetMapping("/meetings/{meetingId}/agenda")
    public ResponseEntity<List<AgendaItemDTO>> getAgenda(@PathVariable Long meetingId) {
        return ResponseEntity.ok(collaborationService.getAgenda(meetingId));
    }

    @PostMapping("/meetings/{meetingId}/agenda")
    public ResponseEntity<AgendaItemDTO> addAgendaItem(
            @PathVariable Long meetingId,
            @Valid @RequestBody AgendaItemDTO request) {
        return new ResponseEntity<>(collaborationService.addAgendaItem(meetingId, request), HttpStatus.CREATED);
    }

    @DeleteMapping("/agenda/{agendaItemId}")
    public ResponseEntity<Void> deleteAgendaItem(@PathVariable Long agendaItemId) {
        collaborationService.deleteAgendaItem(agendaItemId);
        return ResponseEntity.noContent().build();
    }

    // ---- QUICK POLLS ----
    @GetMapping("/meetings/{meetingId}/polls")
    public ResponseEntity<List<PollDTO>> getPolls(@PathVariable Long meetingId) {
        return ResponseEntity.ok(collaborationService.getPolls(meetingId));
    }

    @PostMapping("/meetings/{meetingId}/polls")
    public ResponseEntity<PollDTO> createPoll(
            @PathVariable Long meetingId,
            @Valid @RequestBody PollCreateRequest request) {
        return new ResponseEntity<>(collaborationService.createPoll(meetingId, request), HttpStatus.CREATED);
    }

    @PostMapping("/polls/{pollId}/vote")
    public ResponseEntity<PollDTO> votePoll(
            @PathVariable Long pollId,
            @RequestParam Long optionId) {
        return ResponseEntity.ok(collaborationService.votePoll(pollId, optionId));
    }

    @PatchMapping("/polls/{pollId}/close")
    public ResponseEntity<PollDTO> closePoll(@PathVariable Long pollId) {
        return ResponseEntity.ok(collaborationService.closePoll(pollId));
    }

    // ---- POST-MEETING FEEDBACK ----
    @GetMapping("/meetings/{meetingId}/feedback")
    public ResponseEntity<FeedbackSummaryDTO> getFeedback(@PathVariable Long meetingId) {
        return ResponseEntity.ok(collaborationService.getFeedback(meetingId));
    }

    @PostMapping("/meetings/{meetingId}/feedback")
    public ResponseEntity<FeedbackSummaryDTO> submitFeedback(
            @PathVariable Long meetingId,
            @Valid @RequestBody FeedbackRequest request) {
        return ResponseEntity.ok(collaborationService.submitFeedback(meetingId, request));
    }

    // ---- PER-MEETING CHAT ----
    @GetMapping("/meetings/{meetingId}/chat")
    public ResponseEntity<List<ChatMessageDTO>> getChatMessages(@PathVariable Long meetingId) {
        return ResponseEntity.ok(collaborationService.getChatMessages(meetingId));
    }

    @PostMapping("/meetings/{meetingId}/chat")
    public ResponseEntity<ChatMessageDTO> postChatMessage(
            @PathVariable Long meetingId,
            @Valid @RequestBody ChatMessageDTO request) {
        return new ResponseEntity<>(collaborationService.postChatMessage(meetingId, request), HttpStatus.CREATED);
    }
}
