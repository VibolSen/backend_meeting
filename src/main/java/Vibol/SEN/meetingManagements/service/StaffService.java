package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.StaffRequest;
import Vibol.SEN.meetingManagements.dto.StaffResponse;
import Vibol.SEN.meetingManagements.dto.StaffShiftDTO;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.MeetingStaff;
import Vibol.SEN.meetingManagements.model.Staff;
import Vibol.SEN.meetingManagements.model.StaffShift;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.model.enums.StaffRole;
import Vibol.SEN.meetingManagements.repository.HousekeepingTaskRepository;
import Vibol.SEN.meetingManagements.repository.MeetingStaffRepository;
import Vibol.SEN.meetingManagements.repository.StaffRepository;
import Vibol.SEN.meetingManagements.repository.StaffShiftRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class StaffService {

    private final StaffRepository staffRepository;
    private final UserRepository userRepository;
    private final MeetingStaffRepository meetingStaffRepository;
    private final ActionItemService actionItemService;
    private final StaffShiftRepository staffShiftRepository;
    private final HousekeepingTaskRepository housekeepingTaskRepository;

    @Transactional(readOnly = true)
    public List<StaffResponse> getAllStaff() {
        return staffRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public StaffResponse getStaffById(Long id) {
        Staff staff = staffRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found with ID: " + id));
        return mapToResponse(staff);
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> getStaffByRole(StaffRole role) {
        return staffRepository.findByRole(role).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public StaffResponse createStaff(StaffRequest request) {
        User linkedUser = request.getUserId() != null
                ? userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + request.getUserId()))
                : null;
        Staff staff = Staff.builder()
                .name(request.getName())
                .role(request.getRole())
                .skill(request.getSkill())
                .certifications(request.getCertifications())
                .certificationExpiry(request.getCertificationExpiry())
                .maxWeeklyHours(request.getMaxWeeklyHours() != null ? request.getMaxWeeklyHours() : 40)
                .shiftPattern(request.getShiftPattern() != null && !request.getShiftPattern().isBlank() ? request.getShiftPattern() : "08:00-17:00 Mon-Fri")
                .availabilityStatus(request.getAvailabilityStatus())
                .user(linkedUser)
                .build();
        Staff saved = staffRepository.save(staff);
        return mapToResponse(saved);
    }

    public StaffResponse updateStaff(Long id, StaffRequest request) {
        Staff staff = staffRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found with ID: " + id));

        staff.setName(request.getName());
        staff.setRole(request.getRole());
        staff.setSkill(request.getSkill());
        staff.setCertifications(request.getCertifications());
        staff.setCertificationExpiry(request.getCertificationExpiry());
        if (request.getMaxWeeklyHours() != null) {
            staff.setMaxWeeklyHours(request.getMaxWeeklyHours());
        }
        if (request.getShiftPattern() != null) {
            staff.setShiftPattern(request.getShiftPattern());
        }
        staff.setAvailabilityStatus(request.getAvailabilityStatus());
        if (request.getUserId() != null) {
            User linkedUser = userRepository.findById(request.getUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + request.getUserId()));
            staff.setUser(linkedUser);
        }

        Staff updated = staffRepository.save(staff);
        return mapToResponse(updated);
    }

    public void deleteStaff(Long id) {
        if (!staffRepository.existsById(id)) {
            throw new ResourceNotFoundException("Staff not found with ID: " + id);
        }
        staffRepository.deleteById(id);
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> getAvailableStaffForTimeRange(LocalDateTime start, LocalDateTime end) {
        if (start.isAfter(end) || start.isEqual(end)) {
            throw new BadRequestException("Start time must be before end time");
        }
        Set<Long> onLeaveStaffIds = staffShiftRepository.findByShiftDateAndShiftType(start.toLocalDate(), "LEAVE")
                .stream()
                .map(sh -> sh.getStaff().getStaffId())
                .collect(Collectors.toSet());

        return staffRepository.findAvailableStaffForTimeRange(start, end).stream()
                .filter(s -> !onLeaveStaffIds.contains(s.getStaffId()))
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> getRecommendedStaff(LocalDateTime start, LocalDateTime end, String requiredSkill) {
        List<StaffResponse> candidates = getAvailableStaffForTimeRange(start, end);
        String needle = requiredSkill != null ? requiredSkill.trim().toLowerCase() : "";

        return candidates.stream()
                .sorted(Comparator
                        .comparing((StaffResponse s) -> {
                            if (needle.isEmpty()) return 0;
                            String combined = ((s.getSkill() != null ? s.getSkill() : "") + " " +
                                    (s.getCertifications() != null ? s.getCertifications() : "")).toLowerCase();
                            return combined.contains(needle) ? 0 : 1;
                        })
                        .thenComparing(s -> s.getWeeklyAssignedHours() != null ? s.getWeeklyAssignedHours() : 0.0)
                        .thenComparing(s -> s.getWeeklyAssignedMeetings() != null ? s.getWeeklyAssignedMeetings() : 0))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> getStaffWorkloadSummary() {
        return staffRepository.findAll().stream()
                .map(this::mapToResponse)
                .sorted(Comparator.comparing(s -> s.getWeeklyAssignedHours() != null ? s.getWeeklyAssignedHours() : 0.0, Comparator.reverseOrder()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<StaffShiftDTO> getShifts(Long staffId) {
        List<StaffShift> list = staffId != null
                ? staffShiftRepository.findByStaff_StaffIdOrderByShiftDateDesc(staffId)
                : staffShiftRepository.findAllByOrderByShiftDateDesc();
        return list.stream().map(this::mapShift).collect(Collectors.toList());
    }

    public StaffShiftDTO createShift(StaffShiftDTO req) {
        Staff staff = staffRepository.findById(req.getStaffId())
                .orElseThrow(() -> new ResourceNotFoundException("Staff not found with ID: " + req.getStaffId()));
        StaffShift shift = StaffShift.builder()
                .staff(staff)
                .shiftDate(req.getShiftDate())
                .startTime(req.getStartTime() != null && !req.getStartTime().isBlank() ? req.getStartTime() : "08:00")
                .endTime(req.getEndTime() != null && !req.getEndTime().isBlank() ? req.getEndTime() : "17:00")
                .shiftType(req.getShiftType() != null && !req.getShiftType().isBlank() ? req.getShiftType().toUpperCase() : "SHIFT")
                .notes(req.getNotes())
                .build();
        return mapShift(staffShiftRepository.save(shift));
    }

    public void deleteShift(Long shiftId) {
        if (!staffShiftRepository.existsById(shiftId)) {
            throw new ResourceNotFoundException("Staff shift not found with ID: " + shiftId);
        }
        staffShiftRepository.deleteById(shiftId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAssignmentsForUserEmail(String email) {
        Map<String, Object> result = new HashMap<>();
        Staff staff = staffRepository.findByUser_Email(email).orElse(null);
        User user = userRepository.findByEmail(email).orElse(null);

        result.put("staff", staff != null ? mapToResponse(staff) : null);

        if (staff != null) {
            List<Map<String, Object>> meetings = meetingStaffRepository.findById_StaffId(staff.getStaffId()).stream()
                    .map(ms -> {
                        Map<String, Object> m = new HashMap<>();
                        m.put("meetingId", ms.getMeeting().getMeetingId());
                        m.put("title", ms.getMeeting().getTitle());
                        m.put("purpose", ms.getMeeting().getPurpose());
                        m.put("roomName", ms.getMeeting().getRoom() != null ? ms.getMeeting().getRoom().getName() : "TBA");
                        m.put("roomLocation", ms.getMeeting().getRoom() != null ? ms.getMeeting().getRoom().getLocation() : "");
                        m.put("organizerName", ms.getMeeting().getOrganizer() != null ? ms.getMeeting().getOrganizer().getName() : "");
                        m.put("startTime", ms.getMeeting().getStartTime());
                        m.put("endTime", ms.getMeeting().getEndTime());
                        m.put("status", ms.getMeeting().getStatus());
                        m.put("assignedRole", ms.getAssignedRole());
                        return m;
                    })
                    .collect(Collectors.toList());
            result.put("meetings", meetings);
            result.put("tasks", actionItemService.getByStaffOrUser(staff.getStaffId(), user != null ? user.getUserId() : null));
            result.put("shifts", getShifts(staff.getStaffId()));
            result.put("housekeeping", housekeepingTaskRepository.findAllByOrderByCreatedAtDesc().stream()
                    .filter(h -> h.getAssignedStaff() == null || h.getAssignedStaff().getStaffId().equals(staff.getStaffId()))
                    .map(h -> Map.of(
                            "taskId", h.getTaskId(),
                            "title", h.getTitle(),
                            "roomName", h.getRoom().getName(),
                            "priority", h.getPriority(),
                            "status", h.getStatus(),
                            "checklistNotes", h.getChecklistNotes() != null ? h.getChecklistNotes() : ""
                    ))
                    .collect(Collectors.toList()));
        } else {
            result.put("meetings", List.of());
            result.put("tasks", user != null ? actionItemService.getByUser(user.getUserId(), null) : List.of());
            result.put("shifts", List.of());
            result.put("housekeeping", List.of());
        }
        return result;
    }

    public StaffResponse mapToResponse(Staff staff) {
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDateTime weekStart = monday.atStartOfDay();
        LocalDateTime weekEnd = weekStart.plusDays(7);

        List<MeetingStaff> assignments = meetingStaffRepository.findById_StaffId(staff.getStaffId()).stream()
                .filter(ms -> ms.getMeeting() != null
                        && ms.getMeeting().getStatus() != MeetingStatus.CANCELLED
                        && !ms.getMeeting().getStartTime().isBefore(weekStart)
                        && ms.getMeeting().getStartTime().isBefore(weekEnd))
                .toList();

        double hours = assignments.stream()
                .mapToDouble(ms -> Math.max(0.5, Duration.between(ms.getMeeting().getStartTime(), ms.getMeeting().getEndTime()).toMinutes() / 60.0))
                .sum();

        return StaffResponse.builder()
                .staffId(staff.getStaffId())
                .name(staff.getName())
                .role(staff.getRole())
                .skill(staff.getSkill())
                .certifications(staff.getCertifications())
                .certificationExpiry(staff.getCertificationExpiry())
                .maxWeeklyHours(staff.getMaxWeeklyHours() != null ? staff.getMaxWeeklyHours() : 40)
                .shiftPattern(staff.getShiftPattern() != null ? staff.getShiftPattern() : "08:00-17:00 Mon-Fri")
                .weeklyAssignedMeetings(assignments.size())
                .weeklyAssignedHours(Math.round(hours * 10.0) / 10.0)
                .availabilityStatus(staff.getAvailabilityStatus())
                .userId(staff.getUser() != null ? staff.getUser().getUserId() : null)
                .userEmail(staff.getUser() != null ? staff.getUser().getEmail() : null)
                .build();
    }

    private StaffShiftDTO mapShift(StaffShift sh) {
        return StaffShiftDTO.builder()
                .shiftId(sh.getShiftId())
                .staffId(sh.getStaff().getStaffId())
                .staffName(sh.getStaff().getName())
                .staffRole(sh.getStaff().getRole() != null ? sh.getStaff().getRole().name() : null)
                .shiftDate(sh.getShiftDate())
                .startTime(sh.getStartTime())
                .endTime(sh.getEndTime())
                .shiftType(sh.getShiftType())
                .notes(sh.getNotes())
                .build();
    }
}
