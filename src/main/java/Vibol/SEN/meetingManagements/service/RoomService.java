package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.RoomAvailabilityDTO;
import Vibol.SEN.meetingManagements.dto.RoomRequest;
import Vibol.SEN.meetingManagements.dto.RoomResponse;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.BlackoutDate;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.Room;
import Vibol.SEN.meetingManagements.model.enums.RoomStatus;
import Vibol.SEN.meetingManagements.repository.BlackoutDateRepository;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import Vibol.SEN.meetingManagements.repository.RoomRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class RoomService {

    private final RoomRepository roomRepository;
    private final MeetingRepository meetingRepository;
    private final BlackoutDateRepository blackoutDateRepository;
    private final SystemSettingService systemSettingService;

    @Transactional(readOnly = true)
    public List<RoomResponse> getAllRooms() {
        return roomRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public RoomResponse getRoomById(Long id) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + id));
        return mapToResponse(room);
    }

    public RoomResponse createRoom(RoomRequest request) {
        Room room = Room.builder()
                .name(request.getName())
                .location(request.getLocation())
                .capacity(request.getCapacity())
                .status(request.getStatus())
                .siteName(request.getSiteName() != null && !request.getSiteName().isBlank() ? request.getSiteName().trim() : "HQ Campus")
                .timezone(request.getTimezone() != null && !request.getTimezone().isBlank() ? request.getTimezone().trim() : "Asia/Phnom_Penh")
                .hourlyRate(request.getHourlyRate() != null ? request.getHourlyRate() : 25.0)
                .wheelchairAccessible(request.getWheelchairAccessible() != null ? request.getWheelchairAccessible() : true)
                .hearingLoop(request.getHearingLoop() != null ? request.getHearingLoop() : false)
                .brailleSignage(request.getBrailleSignage() != null ? request.getBrailleSignage() : false)
                .stepFreeAccess(request.getStepFreeAccess() != null ? request.getStepFreeAccess() : true)
                .build();
        Room saved = roomRepository.save(room);
        return mapToResponse(saved);
    }

    public RoomResponse updateRoom(Long id, RoomRequest request) {
        Room room = roomRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + id));

        room.setName(request.getName());
        room.setLocation(request.getLocation());
        room.setCapacity(request.getCapacity());
        room.setStatus(request.getStatus());
        if (request.getSiteName() != null && !request.getSiteName().isBlank()) {
            room.setSiteName(request.getSiteName().trim());
        }
        if (request.getTimezone() != null && !request.getTimezone().isBlank()) {
            room.setTimezone(request.getTimezone().trim());
        }
        if (request.getHourlyRate() != null) room.setHourlyRate(request.getHourlyRate());
        if (request.getWheelchairAccessible() != null) room.setWheelchairAccessible(request.getWheelchairAccessible());
        if (request.getHearingLoop() != null) room.setHearingLoop(request.getHearingLoop());
        if (request.getBrailleSignage() != null) room.setBrailleSignage(request.getBrailleSignage());
        if (request.getStepFreeAccess() != null) room.setStepFreeAccess(request.getStepFreeAccess());

        Room updated = roomRepository.save(room);
        return mapToResponse(updated);
    }

    public void deleteRoom(Long id) {
        if (!roomRepository.existsById(id)) {
            throw new ResourceNotFoundException("Room not found with ID: " + id);
        }
        roomRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public RoomAvailabilityDTO checkRoomAvailability(Long roomId, LocalDateTime start, LocalDateTime end) {
        if (start.isAfter(end) || start.isEqual(end)) {
            throw new BadRequestException("Start time must be before end time");
        }

        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + roomId));

        if (room.getStatus() != RoomStatus.ACTIVE) {
            return RoomAvailabilityDTO.builder()
                    .roomId(room.getRoomId())
                    .name(room.getName())
                    .location(room.getLocation())
                    .capacity(room.getCapacity())
                    .status(room.getStatus())
                    .available(false)
                    .conflictReason("Room is " + room.getStatus())
                    .build();
        }

        String siteName = room.getSiteName() != null ? room.getSiteName() : "HQ Campus";
        if (blackoutDateRepository != null) {
            List<BlackoutDate> blackouts = blackoutDateRepository.findOverlappingBlackouts(roomId, siteName, start, end);
            if (!blackouts.isEmpty()) {
                return RoomAvailabilityDTO.builder()
                        .roomId(room.getRoomId())
                        .name(room.getName())
                        .location(room.getLocation())
                        .capacity(room.getCapacity())
                        .status(room.getStatus())
                        .available(false)
                        .conflictReason("Blackout period: " + blackouts.get(0).getTitle())
                        .build();
            }
        }

        int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));
        List<Meeting> conflicts = meetingRepository.findOverlappingMeetings(roomId, start.minusMinutes(bufferMin), end.plusMinutes(bufferMin));
        boolean isAvailable = conflicts.isEmpty();
        String conflictReason = isAvailable ? null : "Room is occupied by meeting: '" + conflicts.get(0).getTitle() + "'" + (bufferMin > 0 ? " (incl. " + bufferMin + "m buffer)" : "");
        LocalDateTime nextAvailable = isAvailable ? null : conflicts.get(conflicts.size() - 1).getEndTime().plusMinutes(bufferMin);

        return RoomAvailabilityDTO.builder()
                .roomId(room.getRoomId())
                .name(room.getName())
                .location(room.getLocation())
                .capacity(room.getCapacity())
                .status(room.getStatus())
                .available(isAvailable)
                .conflictReason(conflictReason)
                .nextAvailableTime(nextAvailable)
                .build();
    }

    @Transactional(readOnly = true)
    public List<RoomAvailabilityDTO> getAvailableRoomsForSlot(LocalDateTime start, LocalDateTime end, Integer minCapacity) {
        if (start.isAfter(end) || start.isEqual(end)) {
            throw new BadRequestException("Start time must be before end time");
        }

        List<Room> activeRooms = minCapacity != null && minCapacity > 0
                ? roomRepository.findByStatusAndCapacityGreaterThanEqual(RoomStatus.ACTIVE, minCapacity)
                : roomRepository.findByStatus(RoomStatus.ACTIVE);

        int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));
        LocalDateTime bufferedStart = start.minusMinutes(bufferMin);
        LocalDateTime bufferedEnd = end.plusMinutes(bufferMin);

        return activeRooms.stream()
                .map(room -> {
                    String siteName = room.getSiteName() != null ? room.getSiteName() : "HQ Campus";
                    if (blackoutDateRepository != null) {
                        List<BlackoutDate> blackouts = blackoutDateRepository.findOverlappingBlackouts(room.getRoomId(), siteName, start, end);
                        if (!blackouts.isEmpty()) {
                            return RoomAvailabilityDTO.builder()
                                    .roomId(room.getRoomId())
                                    .name(room.getName())
                                    .location(room.getLocation())
                                    .capacity(room.getCapacity())
                                    .status(room.getStatus())
                                    .available(false)
                                    .conflictReason("Blackout period: " + blackouts.get(0).getTitle())
                                    .build();
                        }
                    }
                    boolean hasConflict = meetingRepository.existsOverlappingMeeting(room.getRoomId(), bufferedStart, bufferedEnd);
                    return RoomAvailabilityDTO.builder()
                            .roomId(room.getRoomId())
                            .name(room.getName())
                            .location(room.getLocation())
                            .capacity(room.getCapacity())
                            .status(room.getStatus())
                            .available(!hasConflict)
                            .conflictReason(hasConflict ? "Already booked for selected time" + (bufferMin > 0 ? " (incl. " + bufferMin + "m buffer)" : "") : null)
                            .build();
                })
                .collect(Collectors.toList());
    }

    public RoomResponse mapToResponse(Room room) {
        return RoomResponse.builder()
                .roomId(room.getRoomId())
                .name(room.getName())
                .location(room.getLocation())
                .capacity(room.getCapacity())
                .status(room.getStatus())
                .siteName(room.getSiteName() != null ? room.getSiteName() : "HQ Campus")
                .timezone(room.getTimezone() != null ? room.getTimezone() : "Asia/Phnom_Penh")
                .hourlyRate(room.getHourlyRate() != null ? room.getHourlyRate() : 25.0)
                .wheelchairAccessible(Boolean.TRUE.equals(room.getWheelchairAccessible()))
                .hearingLoop(Boolean.TRUE.equals(room.getHearingLoop()))
                .brailleSignage(Boolean.TRUE.equals(room.getBrailleSignage()))
                .stepFreeAccess(room.getStepFreeAccess() != null ? room.getStepFreeAccess() : true)
                .build();
    }
}
