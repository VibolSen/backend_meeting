package Vibol.SEN.meetingManagements.dto;

import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class EnterpriseDTOs {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class DepartmentCostDTO {
        private Long departmentId;
        private String departmentName;
        private Integer meetingCount;
        private Double totalHours;
        private Double monthlyHourQuota;
        private Double monthlyBudgetQuota;
        private Double roomCost;
        private Double cateringCost;
        private Double laborCost;
        private Double totalCost;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CostChargebackReportDTO {
        private Double totalRoomCost;
        private Double totalCateringCost;
        private Double totalLaborCost;
        private Double grandTotalCost;
        private Double avgCostPerMeeting;
        private List<DepartmentCostDTO> departments;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class EmployeeMeetingLoadDTO {
        private Long userId;
        private String name;
        private String email;
        private String departmentName;
        private Integer totalMeetings;
        private Double totalHours;
        private Double avgHoursPerWeek;
        private Integer backToBackCount;
        private String loadStatus; // HEALTHY, HIGH, OVERLOADED
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class MultiRoomEventRequest {
        private String name;
        private String description;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private List<Long> roomIds;
        private Boolean isHybrid;
        private Boolean isPrivate;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class VisitorCreateRequest {
        private String fullName;
        private String email;
        private String company;
        private Long meetingId;
        private LocalDate visitDate;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class VisitorPassDTO {
        private Long visitorId;
        private String fullName;
        private String email;
        private String company;
        private Long meetingId;
        private String meetingTitle;
        private String hostName;
        private LocalDate visitDate;
        private String badgeCode;
        private Boolean ndaAccepted;
        private LocalDateTime ndaAcceptedAt;
        private LocalDateTime checkedInAt;
        private LocalDateTime checkedOutAt;
        private String status;
    }
}
