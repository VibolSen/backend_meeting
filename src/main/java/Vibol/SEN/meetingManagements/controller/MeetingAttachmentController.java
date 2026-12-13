package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.MeetingAttachmentCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingAttachmentDTO;
import Vibol.SEN.meetingManagements.service.MeetingAttachmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MeetingAttachmentController {

    private final MeetingAttachmentService attachmentService;

    @GetMapping("/meetings/{meetingId}/attachments")
    public ResponseEntity<List<MeetingAttachmentDTO>> getAttachments(@PathVariable Long meetingId) {
        return ResponseEntity.ok(attachmentService.getByMeeting(meetingId));
    }

    @PostMapping("/meetings/{meetingId}/attachments")
    public ResponseEntity<MeetingAttachmentDTO> addAttachment(
            @PathVariable Long meetingId,
            @Valid @RequestBody MeetingAttachmentCreateRequest request) {
        return new ResponseEntity<>(attachmentService.addAttachment(meetingId, request), HttpStatus.CREATED);
    }

    @PostMapping(value = "/meetings/{meetingId}/attachments/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MeetingAttachmentDTO> uploadAttachment(
            @PathVariable Long meetingId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "uploadedById", required = false) Long uploadedById) {
        return new ResponseEntity<>(attachmentService.uploadAttachment(meetingId, file, uploadedById), HttpStatus.CREATED);
    }

    @GetMapping("/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> downloadAttachment(@PathVariable Long attachmentId) {
        MeetingAttachmentService.DownloadedAttachment downloaded = attachmentService.loadAttachment(attachmentId);
        MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
        try {
            if (downloaded.contentType() != null && downloaded.contentType().contains("/")) {
                mediaType = MediaType.parseMediaType(downloaded.contentType());
            }
        } catch (Exception ignored) {}

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloaded.fileName() + "\"")
                .body(downloaded.resource());
    }

    @DeleteMapping("/attachments/{attachmentId}")
    public ResponseEntity<Void> deleteAttachment(@PathVariable Long attachmentId) {
        attachmentService.deleteAttachment(attachmentId);
        return ResponseEntity.noContent().build();
    }
}
