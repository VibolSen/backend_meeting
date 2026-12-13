package Vibol.SEN.meetingManagements.dto;

import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.model.enums.RecurrenceType;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeetingResponse {
    private Long meetingId;
    private String title;
    private String purpose;
    private MeetingStatus status;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Boolean isCheckedIn;
    private LocalDateTime checkedInAt;
    private Boolean isHybrid;
    private String videoProvider;
    private String meetingLink;
    private Boolean isPrivate;

    private Long seriesId;
    private RecurrenceType recurrenceType;

    private UserDTO organizer;
    private RoomResponse room;

    @Builder.Default
    private List<MeetingAttendeeResponse> attendees = new ArrayList<>();

    @Builder.Default
    private List<MeetingMaterialResponse> materials = new ArrayList<>();

    @Builder.Default
    private List<MeetingStaffResponse> staffAssignments = new ArrayList<>();
}
