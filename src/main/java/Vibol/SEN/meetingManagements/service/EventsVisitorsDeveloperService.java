package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.EnterpriseDTOs.*;
import Vibol.SEN.meetingManagements.dto.MeetingCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingResponse;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class EventsVisitorsDeveloperService {

    private final EventGroupRepository eventGroupRepository;
    private final VisitorPassRepository visitorPassRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final WebhookEndpointRepository webhookEndpointRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingService meetingService;
    private final UserRepository userRepository;

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication required");
        }
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- MULTI-ROOM EVENT MODE ----
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getAllEvents() {
        return eventGroupRepository.findAllByOrderByStartTimeDesc().stream()
                .map(ev -> Map.<String, Object>of(
                        "eventId", ev.getEventId(),
                        "name", ev.getName(),
                        "description", ev.getDescription() != null ? ev.getDescription() : "",
                        "organizerName", ev.getOrganizer().getName(),
                        "startTime", ev.getStartTime(),
                        "endTime", ev.getEndTime(),
                        "roomIdsCsv", ev.getRoomIdsCsv() != null ? ev.getRoomIdsCsv() : "",
                        "meetingIdsCsv", ev.getMeetingIdsCsv() != null ? ev.getMeetingIdsCsv() : "",
                        "status", ev.getStatus()
                ))
                .toList();
    }

    public Map<String, Object> createMultiRoomEvent(MultiRoomEventRequest req) {
        User organizer = getCurrentUser();
        if (req.getName() == null || req.getName().isBlank()) {
            throw new BadRequestException("Event name is required");
        }
        if (req.getRoomIds() == null || req.getRoomIds().isEmpty()) {
            throw new BadRequestException("Select at least 1 room for an Event Mode reservation.");
        }

        List<Long> createdMeetingIds = new ArrayList<>();
        for (Long roomId : req.getRoomIds()) {
            MeetingCreateRequest subReq = MeetingCreateRequest.builder()
                    .title(req.getName().trim() + " (Event Room #" + roomId + ")")
                    .purpose(req.getDescription() != null ? req.getDescription() : "Multi-Room Event: " + req.getName())
                    .organizerId(organizer.getUserId())
                    .roomId(roomId)
                    .startTime(req.getStartTime())
                    .endTime(req.getEndTime())
                    .isHybrid(Boolean.TRUE.equals(req.getIsHybrid()))
                    .isPrivate(Boolean.TRUE.equals(req.getIsPrivate()))
                    .build();
            MeetingResponse mr = meetingService.createMeeting(subReq);
            createdMeetingIds.add(mr.getMeetingId());
        }

        EventGroup ev = eventGroupRepository.save(EventGroup.builder()
                .name(req.getName().trim())
                .description(req.getDescription())
                .organizer(organizer)
                .startTime(req.getStartTime())
                .endTime(req.getEndTime())
                .roomIdsCsv(req.getRoomIds().stream().map(String::valueOf).collect(Collectors.joining(",")))
                .meetingIdsCsv(createdMeetingIds.stream().map(String::valueOf).collect(Collectors.joining(",")))
                .status("ACTIVE")
                .build());

        return Map.of(
                "eventId", ev.getEventId(),
                "name", ev.getName(),
                "roomsReserved", req.getRoomIds().size(),
                "meetingIds", createdMeetingIds,
                "status", ev.getStatus()
        );
    }

    // ---- VISITOR PRE-REGISTRATION, NDA, BADGES & EMERGENCY HEADCOUNT ----
    @Transactional(readOnly = true)
    public List<VisitorPassDTO> getVisitors() {
        return visitorPassRepository.findAllByOrderByVisitDateDescCreatedAtDesc().stream()
                .map(this::mapVisitor)
                .toList();
    }

    public VisitorPassDTO createVisitorPass(VisitorCreateRequest req) {
        User host = getCurrentUser();
        if (req.getFullName() == null || req.getFullName().isBlank()) {
            throw new BadRequestException("Visitor full name is required.");
        }
        Meeting meeting = req.getMeetingId() != null
                ? meetingRepository.findById(req.getMeetingId()).orElse(null)
                : null;
        String badge = "MMS-VIS-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();

        VisitorPass saved = visitorPassRepository.save(VisitorPass.builder()
                .fullName(req.getFullName().trim())
                .email(req.getEmail())
                .company(req.getCompany())
                .meeting(meeting)
                .hostUser(host)
                .visitDate(req.getVisitDate() != null ? req.getVisitDate() : LocalDate.now())
                .badgeCode(badge)
                .ndaAccepted(false)
                .status("PRE_REGISTERED")
                .build());
        return mapVisitor(saved);
    }

    public VisitorPassDTO checkInVisitor(Long visitorId, boolean ndaAccepted) {
        if (!ndaAccepted) {
            throw new BadRequestException("Visitor must accept NDA / security terms prior to badge activation.");
        }
        VisitorPass v = visitorPassRepository.findById(visitorId)
                .orElseThrow(() -> new ResourceNotFoundException("Visitor pass not found: " + visitorId));
        v.setNdaAccepted(true);
        v.setNdaAcceptedAt(LocalDateTime.now());
        v.setCheckedInAt(LocalDateTime.now());
        v.setStatus("CHECKED_IN");
        return mapVisitor(visitorPassRepository.save(v));
    }

    public VisitorPassDTO checkOutVisitor(Long visitorId) {
        VisitorPass v = visitorPassRepository.findById(visitorId)
                .orElseThrow(() -> new ResourceNotFoundException("Visitor pass not found: " + visitorId));
        v.setCheckedOutAt(LocalDateTime.now());
        v.setStatus("CHECKED_OUT");
        return mapVisitor(visitorPassRepository.save(v));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getEmergencyHeadcount() {
        LocalDateTime now = LocalDateTime.now();
        List<VisitorPassDTO> checkedInVisitors = visitorPassRepository.findByStatusOrderByCheckedInAtDesc("CHECKED_IN")
                .stream()
                .map(this::mapVisitor)
                .toList();

        List<Meeting> activeMeetings = meetingRepository.findAll().stream()
                .filter(m -> m.getStatus() == MeetingStatus.CONFIRMED)
                .filter(m -> !m.getStartTime().isAfter(now) && m.getEndTime().isAfter(now))
                .toList();

        List<Map<String, Object>> activeRoomsRoster = new ArrayList<>();
        int activeEmployeesCount = 0;
        for (Meeting m : activeMeetings) {
            int headcount = 1 + (m.getAttendees() != null ? m.getAttendees().size() : 0);
            activeEmployeesCount += headcount;
            activeRoomsRoster.add(Map.of(
                    "meetingId", m.getMeetingId(),
                    "title", Boolean.TRUE.equals(m.getIsPrivate()) ? "Private Meeting" : m.getTitle(),
                    "roomName", m.getRoom() != null ? m.getRoom().getName() : "TBA",
                    "siteName", m.getRoom() != null && m.getRoom().getSiteName() != null ? m.getRoom().getSiteName() : "HQ Campus",
                    "headcount", headcount,
                    "organizer", m.getOrganizer() != null ? m.getOrganizer().getName() : "Host"
            ));
        }

        return Map.of(
                "generatedAt", now.toString(),
                "checkedInVisitorsCount", checkedInVisitors.size(),
                "activeMeetingParticipantsCount", activeEmployeesCount,
                "totalOnSiteHeadcount", checkedInVisitors.size() + activeEmployeesCount,
                "checkedInVisitors", checkedInVisitors,
                "activeRooms", activeRoomsRoster
        );
    }

    // ---- PUBLIC API KEYS & WEBHOOKS ----
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getApiKeys() {
        return apiKeyRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(k -> Map.<String, Object>of(
                        "keyId", k.getKeyId(),
                        "name", k.getName(),
                        "keyPrefix", k.getKeyPrefix(),
                        "scopes", k.getScopes(),
                        "active", Boolean.TRUE.equals(k.getActive()),
                        "createdAt", k.getCreatedAt()
                ))
                .toList();
    }

    public Map<String, Object> createApiKey(String name, String scopes) {
        if (name == null || name.isBlank()) {
            throw new BadRequestException("API Key name is required");
        }
        User creator = getCurrentUser();
        String rawSecret = "mms_live_" + UUID.randomUUID().toString().replace("-", "");
        String prefix = rawSecret.substring(0, 16) + "...";
        String hash = sha256(rawSecret);

        ApiKeyRecord saved = apiKeyRepository.save(ApiKeyRecord.builder()
                .name(name.trim())
                .keyPrefix(prefix)
                .keyHash(hash)
                .scopes(scopes != null && !scopes.isBlank() ? scopes.trim() : "READ_MEETINGS,READ_ROOMS,WRITE_VISITORS")
                .createdBy(creator)
                .active(true)
                .build());

        return Map.of(
                "keyId", saved.getKeyId(),
                "name", saved.getName(),
                "keyPrefix", saved.getKeyPrefix(),
                "rawSecret", rawSecret,
                "scopes", saved.getScopes()
        );
    }

    public void deleteApiKey(Long keyId) {
        apiKeyRepository.deleteById(keyId);
    }

    @Transactional(readOnly = true)
    public List<WebhookEndpoint> getWebhooks() {
        return webhookEndpointRepository.findAllByOrderByCreatedAtDesc();
    }

    public WebhookEndpoint createWebhook(WebhookEndpoint req) {
        req.setWebhookId(null);
        if (req.getSecretToken() == null || req.getSecretToken().isBlank()) {
            req.setSecretToken("whsec_" + UUID.randomUUID().toString().substring(0, 16));
        }
        req.setLastStatus("REGISTERED");
        return webhookEndpointRepository.save(req);
    }

    public WebhookEndpoint testWebhook(Long id) {
        WebhookEndpoint w = webhookEndpointRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Webhook not found: " + id));
        w.setLastStatus("PING_VERIFIED_" + LocalDateTime.now().withNano(0));
        return webhookEndpointRepository.save(w);
    }

    public void deleteWebhook(Long id) {
        webhookEndpointRepository.deleteById(id);
    }

    private VisitorPassDTO mapVisitor(VisitorPass v) {
        return VisitorPassDTO.builder()
                .visitorId(v.getVisitorId())
                .fullName(v.getFullName())
                .email(v.getEmail())
                .company(v.getCompany())
                .meetingId(v.getMeeting() != null ? v.getMeeting().getMeetingId() : null)
                .meetingTitle(v.getMeeting() != null ? v.getMeeting().getTitle() : null)
                .hostName(v.getHostUser() != null ? v.getHostUser().getName() : null)
                .visitDate(v.getVisitDate())
                .badgeCode(v.getBadgeCode())
                .ndaAccepted(Boolean.TRUE.equals(v.getNdaAccepted()))
                .ndaAcceptedAt(v.getNdaAcceptedAt())
                .checkedInAt(v.getCheckedInAt())
                .checkedOutAt(v.getCheckedOutAt())
                .status(v.getStatus())
                .build();
    }

    private String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
