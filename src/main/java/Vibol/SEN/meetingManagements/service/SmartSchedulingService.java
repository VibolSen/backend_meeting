package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.SmartSchedulingDTOs.*;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.model.enums.RoomStatus;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class SmartSchedulingService {

    private final RoomRepository roomRepository;
    private final MeetingRepository meetingRepository;
    private final BlackoutDateRepository blackoutDateRepository;
    private final RoomWaitlistRepository waitlistRepository;
    private final UserRepository userRepository;
    private final SystemSettingService systemSettingService;

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication required");
        }
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- FIND-A-TIME + ROOM SUGGESTIONS ----
    @Transactional(readOnly = true)
    public List<SuggestedSlotDTO> findAvailableSlots(FindTimeRequest req) {
        LocalDate date = req.getDate();
        int duration = Math.max(15, req.getDurationMinutes() != null ? req.getDurationMinutes() : 30);
        int minCap = Math.max(req.getMinCapacity() != null ? req.getMinCapacity() : 1,
                req.getAttendeeIds() != null ? req.getAttendeeIds().size() : 1);

        LocalTime open = LocalTime.parse(systemSettingService.getString("booking.operating_hours_start", "08:00"));
        LocalTime close = LocalTime.parse(systemSettingService.getString("booking.operating_hours_end", "18:00"));
        int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));

        List<Room> candidateRooms = roomRepository.findByStatusAndCapacityGreaterThanEqual(RoomStatus.ACTIVE, minCap).stream()
                .filter(r -> req.getSiteName() == null || req.getSiteName().isBlank()
                        || req.getSiteName().equalsIgnoreCase(r.getSiteName()))
                .sorted((a, b) -> Integer.compare(a.getCapacity(), b.getCapacity()))
                .toList();

        if (candidateRooms.isEmpty()) {
            return List.of();
        }

        LocalDateTime dayStart = LocalDateTime.of(date, open);
        LocalDateTime dayEnd = LocalDateTime.of(date, close);
        List<Meeting> dayMeetings = meetingRepository.findByStartTimeBetween(dayStart.minusHours(2), dayEnd.plusHours(2)).stream()
                .filter(m -> m.getStatus() != MeetingStatus.CANCELLED)
                .toList();

        List<SuggestedSlotDTO> suggestions = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now();

        for (LocalTime cursor = open; !cursor.plusMinutes(duration).isAfter(close); cursor = cursor.plusMinutes(30)) {
            LocalDateTime slotStart = LocalDateTime.of(date, cursor);
            LocalDateTime slotEnd = slotStart.plusMinutes(duration);
            if (slotStart.isBefore(now)) continue;

            // Check attendee conflicts
            boolean attendeeBusy = false;
            if (req.getAttendeeIds() != null && !req.getAttendeeIds().isEmpty()) {
                Set<Long> requiredIds = new HashSet<>(req.getAttendeeIds());
                for (Meeting m : dayMeetings) {
                    if (m.getStartTime().isBefore(slotEnd) && m.getEndTime().isAfter(slotStart)) {
                        if (requiredIds.contains(m.getOrganizer().getUserId())
                                || m.getAttendees().stream().anyMatch(a -> requiredIds.contains(a.getUser().getUserId()))) {
                            attendeeBusy = true;
                            break;
                        }
                    }
                }
            }
            if (attendeeBusy) continue;

            for (Room room : candidateRooms) {
                String siteName = room.getSiteName() != null ? room.getSiteName() : "HQ Campus";
                if (!blackoutDateRepository.findOverlappingBlackouts(room.getRoomId(), siteName, slotStart, slotEnd).isEmpty()) {
                    continue;
                }
                LocalDateTime bufStart = slotStart.minusMinutes(bufferMin);
                LocalDateTime bufEnd = slotEnd.plusMinutes(bufferMin);
                boolean roomOccupied = dayMeetings.stream().anyMatch(m ->
                        m.getRoom().getRoomId().equals(room.getRoomId())
                                && m.getStartTime().isBefore(bufEnd)
                                && m.getEndTime().isAfter(bufStart));
                if (!roomOccupied) {
                    int capFitScore = Math.max(50, 100 - Math.max(0, room.getCapacity() - minCap) * 2);
                    suggestions.add(SuggestedSlotDTO.builder()
                            .startTime(slotStart)
                            .endTime(slotEnd)
                            .recommendedRoomId(room.getRoomId())
                            .recommendedRoomName(room.getName())
                            .siteName(siteName)
                            .roomCapacity(room.getCapacity())
                            .score(capFitScore)
                            .reason("All attendees free • Right-sized (" + room.getCapacity() + " seats)")
                            .build());
                    break;
                }
            }
            if (suggestions.size() >= 10) break;
        }
        return suggestions;
    }

    // ---- BLACKOUT DATES ----
    @Transactional(readOnly = true)
    public List<BlackoutDateDTO> getAllBlackouts() {
        return blackoutDateRepository.findAllByOrderByStartDateTimeAsc().stream()
                .map(b -> BlackoutDateDTO.builder()
                        .blackoutId(b.getBlackoutId())
                        .title(b.getTitle())
                        .startDateTime(b.getStartDateTime())
                        .endDateTime(b.getEndDateTime())
                        .roomId(b.getRoom() != null ? b.getRoom().getRoomId() : null)
                        .roomName(b.getRoom() != null ? b.getRoom().getName() : "All Rooms")
                        .siteName(b.getSiteName())
                        .reason(b.getReason())
                        .build())
                .collect(Collectors.toList());
    }

    public BlackoutDateDTO createBlackout(BlackoutDateDTO req) {
        if (!req.getStartDateTime().isBefore(req.getEndDateTime())) {
            throw new BadRequestException("Blackout start must be before end time.");
        }
        Room room = req.getRoomId() != null
                ? roomRepository.findById(req.getRoomId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + req.getRoomId()))
                : null;
        BlackoutDate saved = blackoutDateRepository.save(BlackoutDate.builder()
                .title(req.getTitle().trim())
                .startDateTime(req.getStartDateTime())
                .endDateTime(req.getEndDateTime())
                .room(room)
                .siteName(req.getSiteName())
                .reason(req.getReason())
                .build());
        return BlackoutDateDTO.builder()
                .blackoutId(saved.getBlackoutId())
                .title(saved.getTitle())
                .startDateTime(saved.getStartDateTime())
                .endDateTime(saved.getEndDateTime())
                .roomId(saved.getRoom() != null ? saved.getRoom().getRoomId() : null)
                .roomName(saved.getRoom() != null ? saved.getRoom().getName() : "All Rooms")
                .siteName(saved.getSiteName())
                .reason(saved.getReason())
                .build();
    }

    public void deleteBlackout(Long id) {
        if (!blackoutDateRepository.existsById(id)) {
            throw new ResourceNotFoundException("Blackout date not found with ID: " + id);
        }
        blackoutDateRepository.deleteById(id);
    }

    // ---- WAITLIST ----
    @Transactional(readOnly = true)
    public List<WaitlistResponse> getWaitlist() {
        User current = getCurrentUser();
        boolean isAdmin = current.getRole().name().equals("ADMIN");
        List<RoomWaitlist> list = isAdmin
                ? waitlistRepository.findByOrderByCreatedAtDesc()
                : waitlistRepository.findByRequester_UserIdOrderByCreatedAtDesc(current.getUserId());
        return list.stream().map(this::mapWaitlist).collect(Collectors.toList());
    }

    public WaitlistResponse joinWaitlist(WaitlistRequest req) {
        if (!req.getStartTime().isBefore(req.getEndTime())) {
            throw new BadRequestException("Start time must be before end time.");
        }
        Room room = roomRepository.findById(req.getRoomId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + req.getRoomId()));
        User requester = getCurrentUser();
        RoomWaitlist saved = waitlistRepository.save(RoomWaitlist.builder()
                .room(room)
                .requester(requester)
                .title(req.getTitle().trim())
                .purpose(req.getPurpose())
                .startTime(req.getStartTime())
                .endTime(req.getEndTime())
                .status("WAITING")
                .build());
        return mapWaitlist(saved);
    }

    public void cancelWaitlist(Long id) {
        RoomWaitlist entry = waitlistRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Waitlist entry not found with ID: " + id));
        User current = getCurrentUser();
        if (!current.getRole().name().equals("ADMIN")
                && !entry.getRequester().getUserId().equals(current.getUserId())) {
            throw new AccessDeniedException("You can only cancel your own waitlist entry.");
        }
        entry.setStatus("CANCELLED");
        waitlistRepository.save(entry);
    }

    private WaitlistResponse mapWaitlist(RoomWaitlist w) {
        return WaitlistResponse.builder()
                .waitlistId(w.getWaitlistId())
                .roomId(w.getRoom().getRoomId())
                .roomName(w.getRoom().getName())
                .requesterId(w.getRequester().getUserId())
                .requesterName(w.getRequester().getName())
                .title(w.getTitle())
                .purpose(w.getPurpose())
                .startTime(w.getStartTime())
                .endTime(w.getEndTime())
                .status(w.getStatus())
                .promotedMeetingId(w.getPromotedMeetingId())
                .createdAt(w.getCreatedAt())
                .build();
    }
}
