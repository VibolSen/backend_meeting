package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.MeetingAttachmentCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingAttachmentDTO;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.MeetingAttachment;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.repository.MeetingAttachmentRepository;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class MeetingAttachmentService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "csv", "png", "jpg", "jpeg", "webp"
    );

    private final MeetingAttachmentRepository attachmentRepository;
    private final MeetingRepository meetingRepository;
    private final UserRepository userRepository;
    private final UserService userService;

    @Value("${app.upload.dir:uploads}")
    private String uploadDir;

    @Transactional(readOnly = true)
    public List<MeetingAttachmentDTO> getByMeeting(Long meetingId) {
        return attachmentRepository.findByMeeting_MeetingId(meetingId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public MeetingAttachmentDTO addAttachment(Long meetingId, MeetingAttachmentCreateRequest request) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));

        User uploader = null;
        if (request.getUploadedById() != null) {
            uploader = userRepository.findById(request.getUploadedById()).orElse(meeting.getOrganizer());
        } else {
            uploader = meeting.getOrganizer();
        }

        MeetingAttachment attachment = MeetingAttachment.builder()
                .meeting(meeting)
                .fileName(request.getFileName())
                .fileType(request.getFileType())
                .fileUrl(request.getFileUrl())
                .fileSize(request.getFileSize())
                .uploadedBy(uploader)
                .build();

        MeetingAttachment saved = attachmentRepository.save(attachment);
        return mapToDTO(saved);
    }

    public MeetingAttachmentDTO uploadAttachment(Long meetingId, MultipartFile file, Long uploadedById) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Uploaded file cannot be empty.");
        }

        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));

        String originalName = file.getOriginalFilename() != null ? Paths.get(file.getOriginalFilename()).getFileName().toString() : "attachment";
        String ext = "";
        int dotIdx = originalName.lastIndexOf('.');
        if (dotIdx > 0 && dotIdx < originalName.length() - 1) {
            ext = originalName.substring(dotIdx + 1).toLowerCase();
        }
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("File type '." + ext + "' is not allowed. Permitted: " + String.join(", ", ALLOWED_EXTENSIONS));
        }

        User uploader = uploadedById != null
                ? userRepository.findById(uploadedById).orElse(meeting.getOrganizer())
                : meeting.getOrganizer();

        try {
            Path dirPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(dirPath);

            String storedFileName = UUID.randomUUID() + "." + ext;
            Path targetPath = dirPath.resolve(storedFileName).normalize();
            if (!targetPath.startsWith(dirPath)) {
                throw new BadRequestException("Invalid file path.");
            }
            Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);

            MeetingAttachment attachment = MeetingAttachment.builder()
                    .meeting(meeting)
                    .fileName(originalName)
                    .fileType(file.getContentType() != null ? file.getContentType() : ext.toUpperCase())
                    .fileUrl("local://" + storedFileName)
                    .fileSize(file.getSize())
                    .uploadedBy(uploader)
                    .build();

            MeetingAttachment saved = attachmentRepository.save(attachment);
            return mapToDTO(saved);
        } catch (IOException ex) {
            log.error("Failed to store uploaded file for meeting {}", meetingId, ex);
            throw new BadRequestException("Failed to store file: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public DownloadedAttachment loadAttachment(Long attachmentId) {
        MeetingAttachment att = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found with ID: " + attachmentId));

        if (att.getFileUrl() == null || !att.getFileUrl().startsWith("local://")) {
            throw new BadRequestException("This attachment is an external link and cannot be downloaded from local storage.");
        }

        String storedName = att.getFileUrl().substring("local://".length());
        try {
            Path dirPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path filePath = dirPath.resolve(storedName).normalize();
            if (!filePath.startsWith(dirPath) || !Files.exists(filePath)) {
                throw new ResourceNotFoundException("Stored file not found for attachment ID: " + attachmentId);
            }
            Resource resource = new UrlResource(filePath.toUri());
            return new DownloadedAttachment(att.getFileName(), att.getFileType(), resource);
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Could not read file for attachment ID: " + attachmentId);
        }
    }

    public record DownloadedAttachment(String fileName, String contentType, Resource resource) {}

    public void deleteAttachment(Long attachmentId) {
        MeetingAttachment att = attachmentRepository.findById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment not found with ID: " + attachmentId));

        if (att.getFileUrl() != null && att.getFileUrl().startsWith("local://")) {
            try {
                Path dirPath = Paths.get(uploadDir).toAbsolutePath().normalize();
                Path filePath = dirPath.resolve(att.getFileUrl().substring("local://".length())).normalize();
                if (filePath.startsWith(dirPath)) {
                    Files.deleteIfExists(filePath);
                }
            } catch (IOException ex) {
                log.warn("Could not delete local attachment file for ID {}: {}", attachmentId, ex.getMessage());
            }
        }
        attachmentRepository.deleteById(attachmentId);
    }

    private MeetingAttachmentDTO mapToDTO(MeetingAttachment att) {
        String exposedUrl = (att.getFileUrl() != null && att.getFileUrl().startsWith("local://"))
                ? "/api/attachments/" + att.getAttachmentId() + "/download"
                : att.getFileUrl();

        return MeetingAttachmentDTO.builder()
                .attachmentId(att.getAttachmentId())
                .meetingId(att.getMeeting().getMeetingId())
                .fileName(att.getFileName())
                .fileType(att.getFileType())
                .fileUrl(exposedUrl)
                .fileSize(att.getFileSize())
                .uploadedAt(att.getUploadedAt())
                .uploadedBy(att.getUploadedBy() != null ? userService.mapToDTO(att.getUploadedBy()) : null)
                .build();
    }
}
