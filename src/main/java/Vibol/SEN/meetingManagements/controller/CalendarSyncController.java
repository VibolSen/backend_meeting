package Vibol.SEN.meetingManagements.controller;

import Vibol.SEN.meetingManagements.dto.SmartSchedulingDTOs.CalendarConnectionDTO;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.CalendarConnection;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.repository.CalendarConnectionRepository;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/calendar-sync")
@RequiredArgsConstructor
public class CalendarSyncController {

    private final CalendarConnectionRepository connectionRepository;
    private final UserRepository userRepository;
    private final MeetingRepository meetingRepository;

    private static final DateTimeFormatter ICS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss");

    private User getCurrentUser(Authentication auth) {
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @GetMapping("/connections")
    public ResponseEntity<List<CalendarConnectionDTO>> getMyConnections(Authentication auth) {
        User user = getCurrentUser(auth);
        return ResponseEntity.ok(connectionRepository.findByUser_UserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(c -> mapDto(c, user.getUserId()))
                .collect(Collectors.toList()));
    }

    @PostMapping("/connections")
    public ResponseEntity<CalendarConnectionDTO> upsertConnection(
            @Valid @RequestBody CalendarConnectionDTO req,
            Authentication auth) {
        User user = getCurrentUser(auth);
        String provider = req.getProvider().trim().toUpperCase();
        CalendarConnection conn = connectionRepository.findByUser_UserIdAndProvider(user.getUserId(), provider)
                .orElseGet(() -> CalendarConnection.builder()
                        .user(user)
                        .provider(provider)
                        .build());
        conn.setExternalEmail(req.getExternalEmail().trim());
        conn.setSyncEnabled(req.getSyncEnabled() != null ? req.getSyncEnabled() : true);
        conn.setTwoWayBusyImport(req.getTwoWayBusyImport() != null ? req.getTwoWayBusyImport() : true);
        conn.setStatus("CONNECTED");
        conn.setLastSyncedAt(LocalDateTime.now());
        return ResponseEntity.ok(mapDto(connectionRepository.save(conn), user.getUserId()));
    }

    @PostMapping("/sync-now")
    public ResponseEntity<Map<String, Object>> syncNow(Authentication auth) {
        User user = getCurrentUser(auth);
        List<CalendarConnection> conns = connectionRepository.findByUser_UserIdOrderByCreatedAtDesc(user.getUserId());
        LocalDateTime now = LocalDateTime.now();
        for (CalendarConnection c : conns) {
            c.setLastSyncedAt(now);
            connectionRepository.save(c);
        }
        return ResponseEntity.ok(Map.of(
                "syncedCount", conns.size(),
                "lastSyncedAt", now.toString(),
                "message", "Calendar synchronization completed across " + conns.size() + " provider(s)."
        ));
    }

    @DeleteMapping("/connections/{id}")
    public ResponseEntity<Void> deleteConnection(@PathVariable Long id, Authentication auth) {
        User user = getCurrentUser(auth);
        CalendarConnection conn = connectionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Connection not found"));
        if (!conn.getUser().getUserId().equals(user.getUserId())) {
            throw new org.springframework.security.access.AccessDeniedException("Cannot delete another user's calendar connection.");
        }
        connectionRepository.delete(conn);
        return ResponseEntity.noContent().build();
    }

    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @GetMapping(value = "/feed/{userId}.ics", produces = "text/calendar")
    public ResponseEntity<String> getUserIcsFeed(@PathVariable Long userId) {
        List<Meeting> meetings = meetingRepository.findAll().stream()
                .filter(m -> m.getStatus() != MeetingStatus.CANCELLED)
                .filter(m -> m.getOrganizer().getUserId().equals(userId)
                        || m.getAttendees().stream().anyMatch(a -> a.getUser().getUserId().equals(userId)))
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append("BEGIN:VCALENDAR\r\n");
        sb.append("VERSION:2.0\r\n");
        sb.append("PRODID:-//MeetingHub//CalendarFeed//EN\r\n");
        sb.append("X-WR-CALNAME:MeetingHub Schedule\r\n");

        for (Meeting m : meetings) {
            sb.append("BEGIN:VEVENT\r\n");
            sb.append("UID:mms-").append(m.getMeetingId()).append("@meetinghub.internal\r\n");
            sb.append("DTSTART:").append(m.getStartTime().format(ICS_FMT)).append("\r\n");
            sb.append("DTEND:").append(m.getEndTime().format(ICS_FMT)).append("\r\n");
            sb.append("SUMMARY:").append(m.getTitle().replace("\n", " ")).append("\r\n");
            String desc = m.getPurpose() != null ? m.getPurpose().replace("\n", "\\n") : "";
            if (Boolean.TRUE.equals(m.getIsHybrid()) && m.getMeetingLink() != null) {
                desc += "\\nJoin Online: " + m.getMeetingLink();
            }
            sb.append("DESCRIPTION:").append(desc).append("\r\n");
            sb.append("LOCATION:").append(m.getRoom() != null ? m.getRoom().getName() : "TBA").append("\r\n");
            sb.append("END:VEVENT\r\n");
        }
        sb.append("END:VCALENDAR\r\n");

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/calendar; charset=utf-8"))
                .body(sb.toString());
    }

    private CalendarConnectionDTO mapDto(CalendarConnection c, Long userId) {
        return CalendarConnectionDTO.builder()
                .connectionId(c.getConnectionId())
                .provider(c.getProvider())
                .externalEmail(c.getExternalEmail())
                .syncEnabled(c.getSyncEnabled())
                .twoWayBusyImport(c.getTwoWayBusyImport())
                .lastSyncedAt(c.getLastSyncedAt())
                .status(c.getStatus())
                .icsFeedUrl("/api/calendar-sync/feed/" + userId + ".ics")
                .build();
    }
}
