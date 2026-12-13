package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "staff_shifts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffShift {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "shift_id")
    private Long shiftId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "staff_id", nullable = false)
    private Staff staff;

    @NotNull(message = "Shift date is required")
    @Column(name = "shift_date", nullable = false)
    private LocalDate shiftDate;

    @Column(name = "start_time", length = 20)
    @Builder.Default
    private String startTime = "08:00";

    @Column(name = "end_time", length = 20)
    @Builder.Default
    private String endTime = "17:00";

    @Column(name = "shift_type", nullable = false, length = 30)
    @Builder.Default
    private String shiftType = "SHIFT"; // SHIFT, LEAVE, TRAINING

    @Column(name = "notes", length = 300)
    private String notes;
}
