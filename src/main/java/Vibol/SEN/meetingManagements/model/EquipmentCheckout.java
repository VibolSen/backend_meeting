package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "equipment_checkouts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EquipmentCheckout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "checkout_id")
    private Long checkoutId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private Material material;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meeting_id")
    private Meeting meeting;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "checked_out_by_user_id", nullable = false)
    private User checkedOutBy;

    @Column(name = "quantity", nullable = false)
    @Builder.Default
    private Integer quantity = 1;

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "CHECKED_OUT"; // CHECKED_OUT, RETURNED, OVERDUE

    @Column(name = "condition_on_return", length = 50)
    private String conditionOnReturn; // GOOD, DAMAGED, NEEDS_REPAIR

    @Column(name = "notes", length = 500)
    private String notes;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "checked_out_at", updatable = false)
    private LocalDateTime checkedOutAt;

    @Column(name = "due_return_at")
    private LocalDateTime dueReturnAt;

    @Column(name = "returned_at")
    private LocalDateTime returnedAt;
}
