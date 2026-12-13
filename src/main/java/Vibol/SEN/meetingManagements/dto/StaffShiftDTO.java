package Vibol.SEN.meetingManagements.dto;

import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffShiftDTO {
    private Long shiftId;
    @NotNull(message = "Staff ID is required")
    private Long staffId;
    private String staffName;
    private String staffRole;
    @NotNull(message = "Shift date is required")
    private LocalDate shiftDate;
    private String startTime;
    private String endTime;
    private String shiftType; // SHIFT, LEAVE, TRAINING
    private String notes;
}
