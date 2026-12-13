package Vibol.SEN.meetingManagements.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

public class OperationsDTOs {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class VendorDTO {
        private Long vendorId;
        @NotBlank(message = "Vendor name is required")
        private String name;
        @NotBlank(message = "Category is required")
        private String category;
        private String contactName;
        private String phone;
        private String email;
        private String slaNotes;
        private String status;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CheckoutCreateRequest {
        @NotNull(message = "Material ID is required")
        private Long materialId;
        private Long meetingId;
        @Min(1)
        private Integer quantity;
        private LocalDateTime dueReturnAt;
        private String notes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CheckoutReturnRequest {
        private String conditionOnReturn; // GOOD, DAMAGED, NEEDS_REPAIR
        private String notes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class EquipmentCheckoutDTO {
        private Long checkoutId;
        private Long materialId;
        private String materialName;
        private String materialType;
        private Long meetingId;
        private String meetingTitle;
        private Long checkedOutById;
        private String checkedOutByName;
        private Integer quantity;
        private String status;
        private String conditionOnReturn;
        private String notes;
        private LocalDateTime checkedOutAt;
        private LocalDateTime dueReturnAt;
        private LocalDateTime returnedAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CateringCreateRequest {
        @NotNull(message = "Meeting ID is required")
        private Long meetingId;
        private Long vendorId;
        @Min(1)
        private Integer headcount;
        private Double budgetCap;
        private Double estimatedCost;
        private String menuNotes;
        private String dietaryNotes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class CateringOrderDTO {
        private Long orderId;
        private Long meetingId;
        private String meetingTitle;
        private Long requestedById;
        private String requestedByName;
        private Long vendorId;
        private String vendorName;
        private Integer headcount;
        private Double budgetCap;
        private Double estimatedCost;
        private String menuNotes;
        private String dietaryNotes;
        private String status;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class HousekeepingCreateRequest {
        @NotNull(message = "Room ID is required")
        private Long roomId;
        private Long meetingId;
        private Long assignedStaffId;
        @NotBlank(message = "Title is required")
        private String title;
        private String checklistNotes;
        private String priority;
        private LocalDateTime scheduledFor;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class HousekeepingTaskDTO {
        private Long taskId;
        private Long roomId;
        private String roomName;
        private Long meetingId;
        private String meetingTitle;
        private Long assignedStaffId;
        private String assignedStaffName;
        private String title;
        private String checklistNotes;
        private String priority;
        private String status;
        private LocalDateTime scheduledFor;
        private LocalDateTime completedAt;
        private LocalDateTime createdAt;
    }
}
