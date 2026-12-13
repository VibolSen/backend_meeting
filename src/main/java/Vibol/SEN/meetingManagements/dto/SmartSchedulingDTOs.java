package Vibol.SEN.meetingManagements.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class SmartSchedulingDTOs {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FindTimeRequest {
        @NotNull
        private LocalDate date;
        @Min(15)
        @Builder.Default
        private Integer durationMinutes = 30;
        @Builder.Default
        private Integer minCapacity = 1;
        private String siteName;
        @Builder.Default
        private List<Long> attendeeIds = new ArrayList<>();
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class SuggestedSlotDTO {
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private Long recommendedRoomId;
        private String recommendedRoomName;
        private String siteName;
        private Integer roomCapacity;
        private Integer score;
        private String reason;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class BlackoutDateDTO {
        private Long blackoutId;
        @NotBlank(message = "Title is required")
        private String title;
        @NotNull
        private LocalDateTime startDateTime;
        @NotNull
        private LocalDateTime endDateTime;
        private Long roomId;
        private String roomName;
        private String siteName;
        private String reason;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WaitlistRequest {
        @NotNull
        private Long roomId;
        @NotBlank
        private String title;
        private String purpose;
        @NotNull
        private LocalDateTime startTime;
        @NotNull
        private LocalDateTime endTime;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class WaitlistResponse {
        private Long waitlistId;
        private Long roomId;
        private String roomName;
        private Long requesterId;
        private String requesterName;
        private String title;
        private String purpose;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String status;
        private Long promotedMeetingId;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CalendarConnectionDTO {
        private Long connectionId;
        @NotBlank
        private String provider; // GOOGLE or OUTLOOK
        @NotBlank
        private String externalEmail;
        private Boolean syncEnabled;
        private Boolean twoWayBusyImport;
        private LocalDateTime lastSyncedAt;
        private String status;
        private String icsFeedUrl;
    }
}
