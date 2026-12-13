package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.MeetingCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingResponse;
import Vibol.SEN.meetingManagements.dto.MeetingStaffRequest;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ConflictException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.*;
import Vibol.SEN.meetingManagements.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeetingServiceTest {

    @Mock private MeetingRepository meetingRepository;
    @Mock private RoomRepository roomRepository;
    @Mock private UserRepository userRepository;
    @Mock private MaterialRepository materialRepository;
    @Mock private StaffRepository staffRepository;
    @Mock private MeetingAttendeeRepository attendeeRepository;
    @Mock private MeetingMaterialRepository meetingMaterialRepository;
    @Mock private MeetingStaffRepository meetingStaffRepository;
    @Mock private MaterialService materialService;
    @Mock private NotificationService notificationService;
    @Mock private UserService userService;
    @Mock private RoomService roomService;
    @Mock private AuditLogService auditLogService;
    @Mock private SystemSettingService systemSettingService;
    @Mock private EmailNotificationService emailNotificationService;
    @Mock private ApprovalRepository approvalRepository;
    @Mock private BlackoutDateRepository blackoutDateRepository;
    @Mock private RoomWaitlistRepository roomWaitlistRepository;

    @InjectMocks
    private MeetingService meetingService;

    private Room standardRoom;
    private Room boardRoom;
    private User organizer;
    private User otherUser;
    private LocalDateTime nextMondayStart;
    private LocalDateTime nextMondayEnd;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();

        standardRoom = Room.builder()
                .roomId(1L)
                .name("Focus Room A")
                .location("Floor 2")
                .capacity(10)
                .status(RoomStatus.ACTIVE)
                .build();

        boardRoom = Room.builder()
                .roomId(2L)
                .name("Executive Boardroom")
                .location("Floor 10")
                .capacity(25)
                .status(RoomStatus.ACTIVE)
                .build();

        organizer = User.builder()
                .userId(10L)
                .name("Jane Organizer")
                .email("organizer@meeting.com")
                .role(UserRole.ORGANIZER)
                .status(UserStatus.ACTIVE)
                .bookingAccess(BookingAccessLevel.FULL_ACCESS)
                .build();

        otherUser = User.builder()
                .userId(20L)
                .name("Bob Employee")
                .email("bob@meeting.com")
                .role(UserRole.EMPLOYEE)
                .status(UserStatus.ACTIVE)
                .bookingAccess(BookingAccessLevel.FULL_ACCESS)
                .build();

        LocalDate nextMonday = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        nextMondayStart = nextMonday.atTime(10, 0);
        nextMondayEnd = nextMonday.atTime(11, 0);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void stubDefaultPolicies() {
        lenient().when(systemSettingService.getBoolean(eq("role.employee.can_book"), anyBoolean())).thenReturn(true);
        lenient().when(systemSettingService.getBoolean(eq("role.employee.can_invite_external"), anyBoolean())).thenReturn(true);
        lenient().when(systemSettingService.getInt(eq("scheduling.room_buffer_min"), anyInt())).thenReturn(0);
        lenient().when(systemSettingService.getInt(eq("booking.max_advance_days"), anyInt())).thenReturn(60);
        lenient().when(systemSettingService.getBoolean(eq("booking.allow_weekend_booking"), anyBoolean())).thenReturn(false);
        lenient().when(systemSettingService.getString(eq("booking.operating_hours_start"), anyString())).thenReturn("08:00");
        lenient().when(systemSettingService.getString(eq("booking.operating_hours_end"), anyString())).thenReturn("18:00");
        lenient().when(systemSettingService.getInt(eq("booking.approval_threshold_capacity"), anyInt())).thenReturn(20);
        lenient().when(systemSettingService.getBoolean(eq("role.employee.require_approval"), anyBoolean())).thenReturn(false);
        lenient().when(systemSettingService.getBoolean(eq("role.organizer.require_approval"), anyBoolean())).thenReturn(false);
        lenient().when(systemSettingService.getString(eq("booking.attendee_acceptance_mode"), anyString())).thenReturn("AUTO_ACCEPT");
    }

    @Test
    void createMeeting_standardRoom_autoConfirms() {
        stubDefaultPolicies();
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(standardRoom));
        when(meetingRepository.existsOverlappingMeeting(1L, nextMondayStart, nextMondayEnd)).thenReturn(false);
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizer));
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            m.setMeetingId(100L);
            return m;
        });
        when(attendeeRepository.findById_MeetingId(100L)).thenReturn(List.of());
        when(meetingMaterialRepository.findById_MeetingId(100L)).thenReturn(List.of());
        when(meetingStaffRepository.findById_MeetingId(100L)).thenReturn(List.of());

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Sprint Planning");
        req.setRoomId(1L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);

        MeetingResponse response = meetingService.createMeeting(req);

        assertEquals(MeetingStatus.CONFIRMED, response.getStatus());
        assertEquals("Sprint Planning", response.getTitle());
        verify(roomRepository).findByIdForUpdate(1L);
    }

    @Test
    void createMeeting_boardRoom_routesToPendingApproval() {
        stubDefaultPolicies();
        when(roomRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(boardRoom));
        when(meetingRepository.existsOverlappingMeeting(2L, nextMondayStart, nextMondayEnd)).thenReturn(false);
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizer));
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            m.setMeetingId(101L);
            return m;
        });
        when(attendeeRepository.findById_MeetingId(101L)).thenReturn(List.of());
        when(meetingMaterialRepository.findById_MeetingId(101L)).thenReturn(List.of());
        when(meetingStaffRepository.findById_MeetingId(101L)).thenReturn(List.of());

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Quarterly Board Review");
        req.setRoomId(2L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);

        MeetingResponse response = meetingService.createMeeting(req);

        assertEquals(MeetingStatus.PENDING, response.getStatus());
    }

    @Test
    void createMeeting_overlappingSlot_throwsConflict() {
        stubDefaultPolicies();
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(standardRoom));
        when(meetingRepository.existsOverlappingMeeting(1L, nextMondayStart, nextMondayEnd)).thenReturn(true);
        when(meetingRepository.findOverlappingMeetings(1L, nextMondayStart, nextMondayEnd))
                .thenReturn(List.of(Meeting.builder().title("Existing Sync").build()));

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Conflicting Meeting");
        req.setRoomId(1L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);

        assertThrows(ConflictException.class, () -> meetingService.createMeeting(req));
    }

    @Test
    void createMeeting_busyStaff_throwsConflict() {
        stubDefaultPolicies();
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(standardRoom));
        when(meetingRepository.existsOverlappingMeeting(1L, nextMondayStart, nextMondayEnd)).thenReturn(false);
        when(userRepository.findById(10L)).thenReturn(Optional.of(organizer));
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            m.setMeetingId(102L);
            return m;
        });

        Staff tech = Staff.builder()
                .staffId(5L)
                .name("Alex Tech")
                .role(StaffRole.TECHNICIAN)
                .availabilityStatus(StaffAvailability.AVAILABLE)
                .build();
        when(staffRepository.findById(5L)).thenReturn(Optional.of(tech));
        when(staffRepository.existsOverlappingStaffAssignment(5L, nextMondayStart, nextMondayEnd)).thenReturn(true);

        MeetingStaffRequest staffReq = new MeetingStaffRequest();
        staffReq.setStaffId(5L);

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("AV Setup Meeting");
        req.setRoomId(1L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);
        req.setStaffAssignments(List.of(staffReq));

        assertThrows(ConflictException.class, () -> meetingService.createMeeting(req));
    }

    @Test
    void cancelMeeting_nonOwnerEmployee_throwsAccessDenied() {
        Meeting existing = Meeting.builder()
                .meetingId(55L)
                .title("Private Sync")
                .organizer(organizer)
                .room(standardRoom)
                .status(MeetingStatus.CONFIRMED)
                .build();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        otherUser.getEmail(),
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE"))
                )
        );

        when(meetingRepository.findById(55L)).thenReturn(Optional.of(existing));
        when(userRepository.findByEmail(otherUser.getEmail())).thenReturn(Optional.of(otherUser));

        assertThrows(AccessDeniedException.class, () -> meetingService.cancelMeeting(55L, "unauthorized attempt"));
    }

    @Test
    void cancelMeeting_restoresReservedMaterials() {
        Material projector = Material.builder().materialId(7L).name("Projector").quantityAvailable(2).build();
        Meeting existing = Meeting.builder()
                .meetingId(56L)
                .title("Demo Day")
                .organizer(organizer)
                .room(standardRoom)
                .status(MeetingStatus.CONFIRMED)
                .build();
        MeetingMaterial mm = MeetingMaterial.builder()
                .id(new MeetingMaterialId(56L, 7L))
                .meeting(existing)
                .material(projector)
                .quantityRequested(2)
                .build();

        when(meetingRepository.findById(56L)).thenReturn(Optional.of(existing));
        when(meetingMaterialRepository.findById_MeetingId(56L)).thenReturn(List.of(mm));
        when(meetingRepository.save(any(Meeting.class))).thenReturn(existing);
        when(attendeeRepository.findById_MeetingId(56L)).thenReturn(List.of());
        when(meetingStaffRepository.findById_MeetingId(56L)).thenReturn(List.of());

        MeetingResponse response = meetingService.cancelMeeting(56L, "Rescheduled");

        assertEquals(MeetingStatus.CANCELLED, response.getStatus());
        verify(materialService).releaseMaterialStock(7L, 2);
    }

    @Test
    void createMeeting_endBeforeStart_throwsBadRequest() {
        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Invalid Window");
        req.setRoomId(1L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayEnd);
        req.setEndTime(nextMondayStart);

        assertThrows(BadRequestException.class, () -> meetingService.createMeeting(req));
    }

    @Test
    void createMeeting_withinTurnoverBuffer_throwsConflict() {
        stubDefaultPolicies();
        when(systemSettingService.getInt(eq("scheduling.room_buffer_min"), anyInt())).thenReturn(10);
        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(standardRoom));
        when(meetingRepository.existsOverlappingMeeting(1L, nextMondayStart.minusMinutes(10), nextMondayEnd.plusMinutes(10)))
                .thenReturn(true);
        when(meetingRepository.findOverlappingMeetings(1L, nextMondayStart.minusMinutes(10), nextMondayEnd.plusMinutes(10)))
                .thenReturn(List.of(Meeting.builder().title("Prior Sync").build()));

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Back-to-Back Sync");
        req.setRoomId(1L);
        req.setOrganizerId(10L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);

        ConflictException ex = assertThrows(ConflictException.class, () -> meetingService.createMeeting(req));
        assertTrue(ex.getMessage().contains("10-min turnover buffer"));
    }

    @Test
    void createMeeting_employeeCrossDeptDisabled_throwsBadRequest() {
        stubDefaultPolicies();
        when(systemSettingService.getBoolean(eq("role.employee.can_invite_external"), anyBoolean())).thenReturn(false);

        Department eng = Department.builder().departmentId(1L).name("Engineering").build();
        Department hr = Department.builder().departmentId(2L).name("HR").build();

        User empOrganizer = User.builder()
                .userId(20L)
                .name("Bob Employee")
                .email("bob@meeting.com")
                .role(UserRole.EMPLOYEE)
                .status(UserStatus.ACTIVE)
                .bookingAccess(BookingAccessLevel.FULL_ACCESS)
                .department(eng)
                .build();

        User hrAttendee = User.builder()
                .userId(30L)
                .name("Carol HR")
                .email("carol@meeting.com")
                .role(UserRole.EMPLOYEE)
                .department(hr)
                .build();

        when(roomRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(standardRoom));
        when(meetingRepository.existsOverlappingMeeting(1L, nextMondayStart, nextMondayEnd)).thenReturn(false);
        when(userRepository.findById(20L)).thenReturn(Optional.of(empOrganizer));
        when(userRepository.findById(30L)).thenReturn(Optional.of(hrAttendee));
        when(meetingRepository.save(any(Meeting.class))).thenAnswer(inv -> {
            Meeting m = inv.getArgument(0);
            m.setMeetingId(105L);
            return m;
        });

        MeetingCreateRequest req = new MeetingCreateRequest();
        req.setTitle("Cross-Dept Sync");
        req.setRoomId(1L);
        req.setOrganizerId(20L);
        req.setStartTime(nextMondayStart);
        req.setEndTime(nextMondayEnd);
        req.setAttendeeIds(List.of(30L));

        assertThrows(BadRequestException.class, () -> meetingService.createMeeting(req));
    }
}
