package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.*;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ConflictException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.*;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class MeetingService {

    private final MeetingRepository meetingRepository;
    private final RoomRepository roomRepository;
    private final UserRepository userRepository;
    private final MaterialRepository materialRepository;
    private final StaffRepository staffRepository;
    private final MeetingAttendeeRepository attendeeRepository;
    private final MeetingMaterialRepository meetingMaterialRepository;
    private final MeetingStaffRepository meetingStaffRepository;
    private final MaterialService materialService;
    private final NotificationService notificationService;
    private final UserService userService;
    private final RoomService roomService;
    private final AuditLogService auditLogService;
    private final SystemSettingService systemSettingService;
    private final EmailNotificationService emailNotificationService;
    private final ApprovalRepository approvalRepository;
    private final BlackoutDateRepository blackoutDateRepository;
    private final RoomWaitlistRepository roomWaitlistRepository;

    @Transactional(readOnly = true)
    public List<MeetingResponse> getAllMeetings() {
        return meetingRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public MeetingResponse getMeetingById(Long id) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));
        return mapToResponse(meeting);
    }

    @Transactional(readOnly = true)
    public List<MeetingResponse> getMeetingsByOrganizer(Long organizerId) {
        return meetingRepository.findByOrganizer_UserId(organizerId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MeetingResponse> getMeetingsByStatus(MeetingStatus status) {
        return meetingRepository.findByStatus(status).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<MeetingResponse> getMeetingsForCalendar(Long roomId, LocalDateTime start, LocalDateTime end) {
        if (roomId != null) {
            return meetingRepository.findByRoom_RoomIdAndStartTimeBetween(roomId, start, end).stream()
                    .map(this::mapToResponse)
                    .collect(Collectors.toList());
        }
        return meetingRepository.findByStartTimeBetween(start, end).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public MeetingResponse createMeeting(MeetingCreateRequest request) {
        validateMeetingTimes(request.getStartTime(), request.getEndTime());

        Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + request.getRoomId()));

        if (room.getStatus() != RoomStatus.ACTIVE) {
            throw new BadRequestException("Selected room is not active. Status: " + room.getStatus());
        }

        // Enforce room capacity vs attendee count (Proposal Section 17 Gap #5)
        if (request.getAttendeeIds() != null && request.getAttendeeIds().size() > room.getCapacity()) {
            throw new BadRequestException("Number of invited attendees (" + request.getAttendeeIds().size()
                    + ") exceeds room '" + room.getName() + "' maximum capacity (" + room.getCapacity() + ").");
        }

        // Enforce Blackout Dates (holidays, maintenance windows, company events)
        if (blackoutDateRepository != null) {
            String siteName = room.getSiteName() != null ? room.getSiteName() : "HQ Campus";
            List<BlackoutDate> blackouts = blackoutDateRepository.findOverlappingBlackouts(
                    room.getRoomId(), siteName, request.getStartTime(), request.getEndTime());
            if (!blackouts.isEmpty()) {
                throw new ConflictException("Selected time overlaps with blackout period: '" + blackouts.get(0).getTitle() + "'");
            }
        }

        // 1. Conflict Prevention: Double-booking validation (including dynamic turnover buffer)
        int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));
        LocalDateTime bufferedStart = request.getStartTime().minusMinutes(bufferMin);
        LocalDateTime bufferedEnd = request.getEndTime().plusMinutes(bufferMin);
        if (meetingRepository.existsOverlappingMeeting(room.getRoomId(), bufferedStart, bufferedEnd)) {
            List<Meeting> conflicts = meetingRepository.findOverlappingMeetings(room.getRoomId(), bufferedStart, bufferedEnd);
            String conflictTitle = conflicts.isEmpty() ? "Unknown" : conflicts.get(0).getTitle();
            String bufferNote = bufferMin > 0 ? " (including " + bufferMin + "-min turnover buffer)" : "";
            throw new ConflictException("Room '" + room.getName() + "' is already booked during this time interval" + bufferNote + " by meeting: '" + conflictTitle + "'");
        }

        User authenticatedUser = getAuthenticatedUser();
        User organizer;
        if (authenticatedUser != null && authenticatedUser.getRole() != UserRole.ADMIN) {
            organizer = authenticatedUser;
        } else {
            organizer = userRepository.findById(request.getOrganizerId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organizer not found with ID: " + request.getOrganizerId()));
        }

        // Individual Staff Access Control: Check if user is restricted to View Only (e.g. probation staff, intern)
        if (organizer.getBookingAccess() == BookingAccessLevel.VIEW_ONLY) {
            throw new BadRequestException("Your account is currently set to 'View Only' access (e.g. probationary period) and is restricted from booking meeting rooms. Please contact your administrator.");
        }

        // Dynamic Role & Policy Validations
        if (organizer.getRole() == UserRole.EMPLOYEE && !systemSettingService.getBoolean("role.employee.can_book", true)) {
            throw new BadRequestException("Meeting reservation by employees is currently disabled by administrative policy.");
        }

        int maxDays = systemSettingService.getInt("booking.max_advance_days", 60);
        if (request.getStartTime().isAfter(LocalDateTime.now().plusDays(maxDays))) {
            throw new BadRequestException("Reservations cannot be made more than " + maxDays + " days in advance.");
        }

        boolean allowWeekend = systemSettingService.getBoolean("booking.allow_weekend_booking", false);
        DayOfWeek day = request.getStartTime().getDayOfWeek();
        if (!allowWeekend && (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY)) {
            throw new BadRequestException("Weekend reservations are not allowed under current facility policy.");
        }

        String startHourStr = systemSettingService.getString("booking.operating_hours_start", "08:00");
        String endHourStr = systemSettingService.getString("booking.operating_hours_end", "18:00");
        try {
            LocalTime openingTime = LocalTime.parse(startHourStr);
            LocalTime closingTime = LocalTime.parse(endHourStr);
            LocalTime meetingStart = request.getStartTime().toLocalTime();
            LocalTime meetingEnd = request.getEndTime().toLocalTime();
            if (meetingStart.isBefore(openingTime) || meetingEnd.isAfter(closingTime)) {
                throw new BadRequestException("Meeting must fall within facility operating hours (" + startHourStr + " - " + endHourStr + ").");
            }
        } catch (DateTimeParseException ignored) {}

        if (organizer.getRole() == UserRole.EMPLOYEE && request.getMaterials() != null && !request.getMaterials().isEmpty()) {
            boolean canRequestMaterials = systemSettingService.getBoolean("role.employee.can_request_materials", true);
            if (!canRequestMaterials) {
                throw new BadRequestException("Material requests by employees are disabled by policy.");
            }
        }

        // 2. Dynamic Approval workflow: Threshold-based or role-based requirement
        int threshold = systemSettingService.getInt("booking.approval_threshold_capacity", 20);
        boolean employeeRequireApproval = systemSettingService.getBoolean("role.employee.require_approval", false);
        boolean organizerRequireApproval = systemSettingService.getBoolean("role.organizer.require_approval", false);

        boolean requiresApproval = (room.getCapacity() >= threshold);
        if (organizer.getRole() == UserRole.EMPLOYEE && employeeRequireApproval) {
            requiresApproval = true;
        } else if (organizer.getRole() == UserRole.ORGANIZER && organizerRequireApproval) {
            requiresApproval = true;
        }

        // Spontaneous / last-minute meetings bypass approval and auto-confirm
        int spontaneousBypassMin = systemSettingService.getInt("booking.spontaneous_bypass_minutes", 60);
        boolean isSpontaneous = spontaneousBypassMin > 0
                && !request.getStartTime().isAfter(LocalDateTime.now().plusMinutes(spontaneousBypassMin));
        if (requiresApproval && isSpontaneous) {
            requiresApproval = false;
        }

        MeetingStatus initialStatus = requiresApproval ? MeetingStatus.PENDING : MeetingStatus.CONFIRMED;

        boolean isHybrid = Boolean.TRUE.equals(request.getIsHybrid());
        String videoProvider = isHybrid
                ? (request.getVideoProvider() != null && !request.getVideoProvider().isBlank() ? request.getVideoProvider().trim().toUpperCase() : "ZOOM")
                : null;
        String meetingLink = null;
        if (isHybrid) {
            if (request.getMeetingLink() != null && !request.getMeetingLink().isBlank()) {
                meetingLink = request.getMeetingLink().trim();
            } else {
                String slug = java.util.UUID.randomUUID().toString().substring(0, 8);
                if ("TEAMS".equals(videoProvider)) {
                    meetingLink = "https://teams.microsoft.com/l/meetup-join/mms-" + slug;
                } else if ("GOOGLE_MEET".equals(videoProvider)) {
                    meetingLink = "https://meet.google.com/mms-" + slug.substring(0, 4) + "-" + slug.substring(4);
                } else {
                    meetingLink = "https://zoom.us/j/" + (100000000L + Math.abs(slug.hashCode()) % 900000000L);
                }
            }
        }

        Meeting meeting = Meeting.builder()
                .title(request.getTitle())
                .purpose(request.getPurpose())
                .organizer(organizer)
                .room(room)
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .status(initialStatus)
                .isHybrid(isHybrid)
                .videoProvider(videoProvider)
                .meetingLink(meetingLink)
                .isPrivate(Boolean.TRUE.equals(request.getIsPrivate()))
                .build();

        Meeting savedMeeting = meetingRepository.save(meeting);

        if (isSpontaneous && initialStatus == MeetingStatus.CONFIRMED && approvalRepository != null) {
            approvalRepository.save(Approval.builder()
                    .meeting(savedMeeting)
                    .approver(organizer)
                    .decision(ApprovalDecision.AUTO_CONFIRMED)
                    .comments("Spontaneous / last-minute meeting auto-confirmed (within " + spontaneousBypassMin + " min)")
                    .build());
        }

        // 3. Attach attendees with dynamic acceptance mode
        String attendeeMode = systemSettingService.getString("booking.attendee_acceptance_mode", "AUTO_ACCEPT");
        AttendeeResponseStatus initialAttendeeStatus = "AUTO_ACCEPT".equalsIgnoreCase(attendeeMode)
                ? AttendeeResponseStatus.ACCEPTED
                : AttendeeResponseStatus.PENDING;

        boolean canInviteCrossDept = organizer.getRole() != UserRole.EMPLOYEE
                || systemSettingService.getBoolean("role.employee.can_invite_external", true);

        if (request.getAttendeeIds() != null) {
            for (Long userId : request.getAttendeeIds()) {
                User attendeeUser = userRepository.findById(userId)
                        .orElseThrow(() -> new ResourceNotFoundException("Attendee user not found with ID: " + userId));

                if (!canInviteCrossDept && isCrossDepartment(organizer, attendeeUser)) {
                    throw new BadRequestException("Cross-department attendee invitations by employees are disabled by administrative policy.");
                }

                MeetingAttendee attendee = MeetingAttendee.builder()
                        .id(new MeetingAttendeeId(savedMeeting.getMeetingId(), attendeeUser.getUserId()))
                        .meeting(savedMeeting)
                        .user(attendeeUser)
                        .responseStatus(initialAttendeeStatus)
                        .build();
                MeetingAttendee savedAttendee = attendeeRepository.save(attendee);
                savedMeeting.getAttendees().add(savedAttendee);
            }
        }

        // 4. Reserve materials & equipment
        if (request.getMaterials() != null) {
            for (MeetingMaterialRequest matReq : request.getMaterials()) {
                materialService.reserveMaterialStock(matReq.getMaterialId(), matReq.getQuantityRequested());
                Material material = materialRepository.findById(matReq.getMaterialId()).orElseThrow();

                MeetingMaterial mm = MeetingMaterial.builder()
                        .id(new MeetingMaterialId(savedMeeting.getMeetingId(), material.getMaterialId()))
                        .meeting(savedMeeting)
                        .material(material)
                        .quantityRequested(matReq.getQuantityRequested())
                        .build();
                MeetingMaterial savedMm = meetingMaterialRepository.save(mm);
                savedMeeting.getMaterials().add(savedMm);
            }
        }

        // 5. Staff assignment & overlap conflict validation
        if (request.getStaffAssignments() != null) {
            for (MeetingStaffRequest staffReq : request.getStaffAssignments()) {
                Staff staff = staffRepository.findById(staffReq.getStaffId())
                        .orElseThrow(() -> new ResourceNotFoundException("Staff not found with ID: " + staffReq.getStaffId()));

                if (staff.getAvailabilityStatus() != StaffAvailability.AVAILABLE) {
                    throw new ConflictException("Staff member '" + staff.getName() + "' is not available (status: " + staff.getAvailabilityStatus() + ")");
                }
                if (staffRepository.existsOverlappingStaffAssignment(staff.getStaffId(), request.getStartTime(), request.getEndTime())) {
                    throw new ConflictException("Staff member '" + staff.getName() + "' is already assigned to another meeting during this time interval");
                }

                MeetingStaff ms = MeetingStaff.builder()
                        .id(new MeetingStaffId(savedMeeting.getMeetingId(), staff.getStaffId()))
                        .meeting(savedMeeting)
                        .staff(staff)
                        .assignedRole(staffReq.getAssignedRole() != null ? staffReq.getAssignedRole() : staff.getRole().name())
                        .build();
                MeetingStaff savedMs = meetingStaffRepository.save(ms);
                savedMeeting.getStaffAssignments().add(savedMs);
            }
        }

        // 6. Broadcast notification
        String msg = initialStatus == MeetingStatus.CONFIRMED
                ? "Meeting confirmed: '" + savedMeeting.getTitle() + "' in " + room.getName()
                : "Meeting requested (pending approval): '" + savedMeeting.getTitle() + "'";
        notificationService.broadcastMeetingNotification(savedMeeting, NotificationType.CONFIRMATION, msg);

        if (initialStatus == MeetingStatus.CONFIRMED) {
            List<String> attendeeEmails = savedMeeting.getAttendees().stream()
                    .map(a -> a.getUser().getEmail())
                    .filter(e -> e != null && !e.isBlank())
                    .collect(Collectors.toList());
            emailNotificationService.sendMeetingInvitation(savedMeeting, attendeeEmails);
        }

        // 7. Record Audit Log
        auditLogService.recordUserAction(
                organizer,
                AuditActionType.CREATE,
                AuditEntityType.MEETING,
                savedMeeting.getMeetingId(),
                savedMeeting.getTitle(),
                "Booked room " + room.getName() + " with " + initialStatus + " status"
        );

        return mapToResponse(savedMeeting);
    }

    public MeetingResponse updateMeeting(Long id, MeetingUpdateRequest request) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));
        assertCanModifyMeeting(meeting);

        LocalDateTime newStart = request.getStartTime() != null ? request.getStartTime() : meeting.getStartTime();
        LocalDateTime newEnd = request.getEndTime() != null ? request.getEndTime() : meeting.getEndTime();
        Long newRoomId = request.getRoomId() != null ? request.getRoomId() : meeting.getRoom().getRoomId();

        validateMeetingTimes(newStart, newEnd);

        Room lockedRoom = roomRepository.findByIdForUpdate(newRoomId)
                .orElseThrow(() -> new ResourceNotFoundException("Room not found with ID: " + newRoomId));

        // Check conflict excluding current meeting (including dynamic turnover buffer)
        int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));
        if (meetingRepository.existsOverlappingMeetingExcluding(newRoomId, id, newStart.minusMinutes(bufferMin), newEnd.plusMinutes(bufferMin))) {
            throw new ConflictException("Room is already booked during the updated time interval" + (bufferMin > 0 ? " (including " + bufferMin + "-min turnover buffer)" : ""));
        }

        if (request.getRoomId() != null && !request.getRoomId().equals(meeting.getRoom().getRoomId())) {
            meeting.setRoom(lockedRoom);
        }

        if (request.getTitle() != null) meeting.setTitle(request.getTitle());
        if (request.getPurpose() != null) meeting.setPurpose(request.getPurpose());
        meeting.setStartTime(newStart);
        meeting.setEndTime(newEnd);

        if (request.getStatus() != null) {
            meeting.setStatus(request.getStatus());
        }

        // Synchronize attendees if provided
        if (request.getAttendeeIds() != null) {
            List<MeetingAttendee> currentAttendees = attendeeRepository.findById_MeetingId(id);
            Set<Long> targetUserIds = new HashSet<>(request.getAttendeeIds());

            // Remove attendees no longer in the list
            for (MeetingAttendee current : currentAttendees) {
                if (!targetUserIds.contains(current.getUser().getUserId())) {
                    attendeeRepository.delete(current);
                }
            }

            Set<Long> existingUserIds = currentAttendees.stream()
                    .map(a -> a.getUser().getUserId())
                    .collect(Collectors.toSet());

            // Add newly invited attendees
            boolean canInviteCrossDept = meeting.getOrganizer() == null
                    || meeting.getOrganizer().getRole() != UserRole.EMPLOYEE
                    || systemSettingService.getBoolean("role.employee.can_invite_external", true);

            for (Long userId : targetUserIds) {
                if (!existingUserIds.contains(userId)) {
                    User attendeeUser = userRepository.findById(userId)
                            .orElseThrow(() -> new ResourceNotFoundException("Attendee user not found with ID: " + userId));

                    if (!canInviteCrossDept && isCrossDepartment(meeting.getOrganizer(), attendeeUser)) {
                        throw new BadRequestException("Cross-department attendee invitations by employees are disabled by administrative policy.");
                    }

                    String attendeeMode = systemSettingService.getString("booking.attendee_acceptance_mode", "AUTO_ACCEPT");
                    AttendeeResponseStatus attendeeStatus = "AUTO_ACCEPT".equalsIgnoreCase(attendeeMode)
                            ? AttendeeResponseStatus.ACCEPTED
                            : AttendeeResponseStatus.PENDING;

                    MeetingAttendee attendee = MeetingAttendee.builder()
                            .id(new MeetingAttendeeId(meeting.getMeetingId(), attendeeUser.getUserId()))
                            .meeting(meeting)
                            .user(attendeeUser)
                            .responseStatus(attendeeStatus)
                            .build();
                    attendeeRepository.save(attendee);

                    // Notify newly invited attendee
                    notificationService.createNotification(
                            meeting,
                            attendeeUser,
                            NotificationType.CONFIRMATION,
                            "You have been invited to meeting: '" + meeting.getTitle() + "'"
                    );
                }
            }
        }

        Meeting updated = meetingRepository.save(meeting);
        notificationService.broadcastMeetingNotification(updated, NotificationType.CHANGE, "Meeting details updated: '" + updated.getTitle() + "'");
        auditLogService.recordSystemAction(
                AuditActionType.UPDATE,
                AuditEntityType.MEETING,
                updated.getMeetingId(),
                updated.getTitle(),
                "Updated schedule or details for meeting in room " + updated.getRoom().getName()
        );
        return mapToResponse(updated);
    }

    public MeetingResponse approveMeeting(Long id) {
        return approveMeeting(id, null);
    }

    public MeetingResponse approveMeeting(Long id, String comments) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));

        if (meeting.getStatus() != MeetingStatus.PENDING) {
            throw new BadRequestException("Only PENDING meetings can be approved. Current status: " + meeting.getStatus());
        }

        meeting.setStatus(MeetingStatus.CONFIRMED);
        Meeting approved = meetingRepository.save(meeting);

        if (approvalRepository != null) {
            approvalRepository.save(Approval.builder()
                    .meeting(approved)
                    .approver(getAuthenticatedUser())
                    .decision(ApprovalDecision.APPROVED)
                    .comments(comments != null && !comments.isBlank() ? comments.trim() : "Approved by administrator")
                    .build());
        }

        notificationService.broadcastMeetingNotification(approved, NotificationType.CONFIRMATION, "Meeting approved: '" + approved.getTitle() + "'");

        List<String> approvedEmails = attendeeRepository.findById_MeetingId(id).stream()
                .map(a -> a.getUser().getEmail())
                .filter(e -> e != null && !e.isBlank())
                .collect(Collectors.toList());
        emailNotificationService.sendMeetingInvitation(approved, approvedEmails);

        auditLogService.recordSystemAction(
                AuditActionType.APPROVE,
                AuditEntityType.MEETING,
                approved.getMeetingId(),
                approved.getTitle(),
                comments != null && !comments.isBlank()
                        ? "Administrator approved booking: " + comments.trim()
                        : "Administrator approved high-capacity boardroom booking"
        );
        return mapToResponse(approved);
    }

    public MeetingResponse rejectMeeting(Long id, String comments) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));

        if (meeting.getStatus() != MeetingStatus.PENDING) {
            throw new BadRequestException("Only PENDING meetings can be rejected. Current status: " + meeting.getStatus());
        }

        meeting.setStatus(MeetingStatus.CANCELLED);

        List<MeetingMaterial> materials = meetingMaterialRepository.findById_MeetingId(id);
        for (MeetingMaterial mm : materials) {
            materialService.releaseMaterialStock(mm.getMaterial().getMaterialId(), mm.getQuantityRequested());
        }

        Meeting rejected = meetingRepository.save(meeting);

        if (approvalRepository != null) {
            approvalRepository.save(Approval.builder()
                    .meeting(rejected)
                    .approver(getAuthenticatedUser())
                    .decision(ApprovalDecision.REJECTED)
                    .comments(comments != null && !comments.isBlank() ? comments.trim() : "Rejected by administrator")
                    .build());
        }

        String msg = "Meeting request rejected: '" + rejected.getTitle() + "'"
                + (comments != null && !comments.isBlank() ? " (Reason: " + comments.trim() + ")" : "");
        notificationService.broadcastMeetingNotification(rejected, NotificationType.CANCELLATION, msg);

        auditLogService.recordSystemAction(
                AuditActionType.CANCEL,
                AuditEntityType.MEETING,
                rejected.getMeetingId(),
                rejected.getTitle(),
                msg
        );
        return mapToResponse(rejected);
    }

    @Transactional(readOnly = true)
    public List<ApprovalResponse> getApprovalHistory(Long meetingId) {
        return approvalRepository.findByMeeting_MeetingIdOrderByDecidedAtDesc(meetingId).stream()
                .map(a -> ApprovalResponse.builder()
                        .approvalId(a.getApprovalId())
                        .meetingId(a.getMeeting().getMeetingId())
                        .approverId(a.getApprover() != null ? a.getApprover().getUserId() : null)
                        .approverName(a.getApprover() != null ? a.getApprover().getName() : "System")
                        .approverEmail(a.getApprover() != null ? a.getApprover().getEmail() : null)
                        .decision(a.getDecision())
                        .comments(a.getComments())
                        .decidedAt(a.getDecidedAt())
                        .build())
                .collect(Collectors.toList());
    }

    public MeetingResponse cancelMeeting(Long id, String reason) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));
        assertCanModifyMeeting(meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Meeting is already cancelled");
        }

        meeting.setStatus(MeetingStatus.CANCELLED);

        // Release allocated materials back to stock
        List<MeetingMaterial> materials = meetingMaterialRepository.findById_MeetingId(id);
        for (MeetingMaterial mm : materials) {
            materialService.releaseMaterialStock(mm.getMaterial().getMaterialId(), mm.getQuantityRequested());
        }

        Meeting cancelled = meetingRepository.save(meeting);
        String cancelMsg = "Meeting cancelled: '" + cancelled.getTitle() + "'" + (reason != null ? " (Reason: " + reason + ")" : "");
        notificationService.broadcastMeetingNotification(cancelled, NotificationType.CANCELLATION, cancelMsg);

        List<String> cancelEmails = attendeeRepository.findById_MeetingId(id).stream()
                .map(a -> a.getUser().getEmail())
                .filter(e -> e != null && !e.isBlank())
                .collect(Collectors.toList());
        emailNotificationService.sendMeetingCancellation(cancelled, cancelEmails, reason);

        auditLogService.recordSystemAction(
                AuditActionType.CANCEL,
                AuditEntityType.MEETING,
                cancelled.getMeetingId(),
                cancelled.getTitle(),
                "Meeting cancelled. Reason: " + (reason != null ? reason : "No reason specified")
        );

        // Auto-promote first matching RoomWaitlist entry if slot is now clear
        promoteWaitlistIfAvailable(cancelled);

        return mapToResponse(cancelled);
    }

    private void promoteWaitlistIfAvailable(Meeting cancelled) {
        if (roomWaitlistRepository == null || cancelled.getRoom() == null) return;
        try {
            List<RoomWaitlist> waiting = roomWaitlistRepository
                    .findByRoom_RoomIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThanOrderByCreatedAtAsc(
                            cancelled.getRoom().getRoomId(),
                            "WAITING",
                            cancelled.getEndTime(),
                            cancelled.getStartTime()
                    );
            if (waiting.isEmpty()) return;

            int bufferMin = Math.max(0, systemSettingService.getInt("scheduling.room_buffer_min", 5));
            for (RoomWaitlist entry : waiting) {
                boolean hasConflict = meetingRepository.existsOverlappingMeeting(
                        cancelled.getRoom().getRoomId(),
                        entry.getStartTime().minusMinutes(bufferMin),
                        entry.getEndTime().plusMinutes(bufferMin)
                );
                if (!hasConflict) {
                    Meeting promoted = meetingRepository.save(Meeting.builder()
                            .title(entry.getTitle())
                            .purpose(entry.getPurpose() != null ? entry.getPurpose() : "Auto-booked from room waitlist")
                            .organizer(entry.getRequester())
                            .room(entry.getRoom())
                            .startTime(entry.getStartTime())
                            .endTime(entry.getEndTime())
                            .status(MeetingStatus.CONFIRMED)
                            .build());
                    entry.setStatus("PROMOTED");
                    entry.setPromotedMeetingId(promoted.getMeetingId());
                    roomWaitlistRepository.save(entry);
                    notificationService.createNotification(
                            promoted,
                            entry.getRequester(),
                            NotificationType.CONFIRMATION,
                            "Waitlist Auto-Booked: Room '" + entry.getRoom().getName() + "' became free and '" + promoted.getTitle() + "' is now CONFIRMED!"
                    );
                    break;
                }
            }
        } catch (Exception ex) {
            log.warn("Waitlist promotion skipped for meeting #{}: {}", cancelled.getMeetingId(), ex.getMessage());
        }
    }

    public void updateAttendeeStatus(Long meetingId, Long userId, AttendeeResponseStatus status) {
        assertCanUpdateRsvp(userId);
        MeetingAttendee attendee = attendeeRepository.findById_MeetingIdAndId_UserId(meetingId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Attendee record not found for meeting: " + meetingId + " and user: " + userId));

        attendee.setResponseStatus(status);
        attendeeRepository.save(attendee);
    }

    private User getAuthenticatedUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }
        return userRepository.findByEmail(auth.getName()).orElse(null);
    }

    private void assertCanModifyMeeting(Meeting meeting) {
        User current = getAuthenticatedUser();
        if (current == null) {
            return; // Internal/scheduler invocation without HTTP security context
        }
        if (current.getRole() == UserRole.ADMIN) {
            return;
        }
        if (meeting.getOrganizer() == null || !meeting.getOrganizer().getUserId().equals(current.getUserId())) {
            throw new AccessDeniedException("Only the meeting organizer or an administrator can modify this meeting.");
        }
    }

    private void assertCanUpdateRsvp(Long targetUserId) {
        User current = getAuthenticatedUser();
        if (current == null || current.getRole() == UserRole.ADMIN) {
            return;
        }
        if (!current.getUserId().equals(targetUserId)) {
            throw new AccessDeniedException("You can only update your own RSVP status.");
        }
    }

    private boolean isCrossDepartment(User organizer, User attendee) {
        if (organizer == null || attendee == null) {
            return false;
        }
        if (organizer.getDepartment() == null || attendee.getDepartment() == null) {
            return true;
        }
        return !organizer.getDepartment().getDepartmentId().equals(attendee.getDepartment().getDepartmentId());
    }

    private void validateMeetingTimes(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new BadRequestException("Start time and End time must be specified");
        }
        if (!start.isBefore(end)) {
            throw new BadRequestException("Start time must be strictly before end time");
        }
    }

    public MeetingResponse checkInMeeting(Long id) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));
        assertCanModifyMeeting(meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cannot check in to a cancelled meeting");
        }

        meeting.setIsCheckedIn(true);
        meeting.setCheckedInAt(LocalDateTime.now());
        Meeting updated = meetingRepository.save(meeting);

        auditLogService.recordSystemAction(
                AuditActionType.UPDATE,
                AuditEntityType.MEETING,
                updated.getMeetingId(),
                updated.getTitle(),
                "Meeting presence checked in for room " + updated.getRoom().getName()
        );

        return mapToResponse(updated);
    }

    public MeetingResponse endMeetingEarly(Long id) {
        Meeting meeting = meetingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + id));
        assertCanModifyMeeting(meeting);

        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new BadRequestException("Cannot end a cancelled meeting");
        }

        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(meeting.getStartTime())) {
            meeting.setEndTime(now);
        }
        meeting.setStatus(MeetingStatus.COMPLETED);
        Meeting updated = meetingRepository.save(meeting);

        // Release allocated materials back to stock
        List<MeetingMaterial> materials = meetingMaterialRepository.findById_MeetingId(id);
        for (MeetingMaterial mm : materials) {
            materialService.releaseMaterialStock(mm.getMaterial().getMaterialId(), mm.getQuantityRequested());
        }

        auditLogService.recordSystemAction(
                AuditActionType.UPDATE,
                AuditEntityType.MEETING,
                updated.getMeetingId(),
                updated.getTitle(),
                "Meeting concluded early and room " + updated.getRoom().getName() + " released"
        );

        return mapToResponse(updated);
    }

    public MeetingResponse mapToResponse(Meeting meeting) {
        List<MeetingAttendeeResponse> attendeeResponses = attendeeRepository.findById_MeetingId(meeting.getMeetingId()).stream()
                .map(a -> MeetingAttendeeResponse.builder()
                        .userId(a.getUser().getUserId())
                        .name(a.getUser().getName())
                        .email(a.getUser().getEmail())
                        .responseStatus(a.getResponseStatus())
                        .build())
                .collect(Collectors.toList());

        List<MeetingMaterialResponse> materialResponses = meetingMaterialRepository.findById_MeetingId(meeting.getMeetingId()).stream()
                .map(m -> MeetingMaterialResponse.builder()
                        .materialId(m.getMaterial().getMaterialId())
                        .name(m.getMaterial().getName())
                        .type(m.getMaterial().getType())
                        .quantityRequested(m.getQuantityRequested())
                        .build())
                .collect(Collectors.toList());

        List<MeetingStaffResponse> staffResponses = meetingStaffRepository.findById_MeetingId(meeting.getMeetingId()).stream()
                .map(s -> MeetingStaffResponse.builder()
                        .staffId(s.getStaff().getStaffId())
                        .name(s.getStaff().getName())
                        .role(s.getStaff().getRole())
                        .assignedRole(s.getAssignedRole())
                        .build())
                .collect(Collectors.toList());

        boolean hidePrivateDetails = false;
        if (Boolean.TRUE.equals(meeting.getIsPrivate())) {
            User viewer = getAuthenticatedUser();
            if (viewer != null && viewer.getRole() != UserRole.ADMIN) {
                boolean isOrg = meeting.getOrganizer() != null && meeting.getOrganizer().getUserId().equals(viewer.getUserId());
                boolean isAtt = attendeeResponses.stream().anyMatch(a -> a.getUserId().equals(viewer.getUserId()));
                boolean isStaff = meetingStaffRepository.findById_MeetingId(meeting.getMeetingId()).stream()
                        .anyMatch(ms -> ms.getStaff() != null && ms.getStaff().getUser() != null
                                && ms.getStaff().getUser().getUserId().equals(viewer.getUserId()));
                if (!isOrg && !isAtt && !isStaff) {
                    hidePrivateDetails = true;
                }
            }
        }

        return MeetingResponse.builder()
                .meetingId(meeting.getMeetingId())
                .title(hidePrivateDetails ? "Private Meeting (Confidential)" : meeting.getTitle())
                .purpose(hidePrivateDetails ? "Confidential agenda" : meeting.getPurpose())
                .status(meeting.getStatus())
                .startTime(meeting.getStartTime())
                .endTime(meeting.getEndTime())
                .isCheckedIn(Boolean.TRUE.equals(meeting.getIsCheckedIn()))
                .checkedInAt(meeting.getCheckedInAt())
                .isHybrid(Boolean.TRUE.equals(meeting.getIsHybrid()))
                .videoProvider(hidePrivateDetails ? null : meeting.getVideoProvider())
                .meetingLink(hidePrivateDetails ? null : meeting.getMeetingLink())
                .isPrivate(Boolean.TRUE.equals(meeting.getIsPrivate()))
                .createdAt(meeting.getCreatedAt())
                .updatedAt(meeting.getUpdatedAt())
                .seriesId(meeting.getRecurringSeries() != null ? meeting.getRecurringSeries().getSeriesId() : null)
                .recurrenceType(meeting.getRecurringSeries() != null ? meeting.getRecurringSeries().getRecurrenceType() : null)
                .organizer(userService.mapToDTO(meeting.getOrganizer()))
                .room(roomService.mapToResponse(meeting.getRoom()))
                .attendees(hidePrivateDetails ? List.of() : attendeeResponses)
                .materials(hidePrivateDetails ? List.of() : materialResponses)
                .staffAssignments(staffResponses)
                .build();
    }
}
