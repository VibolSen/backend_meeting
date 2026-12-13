package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "catering_orders")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CateringOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "order_id")
    private Long orderId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requested_by_user_id", nullable = false)
    private User requestedBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendor_id")
    private Vendor vendor;

    @Column(name = "headcount", nullable = false)
    @Builder.Default
    private Integer headcount = 5;

    @Column(name = "budget_cap")
    private Double budgetCap;

    @Column(name = "estimated_cost")
    @Builder.Default
    private Double estimatedCost = 0.0;

    @Column(name = "menu_notes", length = 500)
    private String menuNotes;

    @Column(name = "dietary_notes", length = 500)
    private String dietaryNotes;

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "REQUESTED"; // REQUESTED, APPROVED, PREPARING, DELIVERED, CANCELLED

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
