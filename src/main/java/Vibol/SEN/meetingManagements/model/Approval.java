package Vibol.SEN.meetingManagements.model;

import Vibol.SEN.meetingManagements.model.enums.ApprovalDecision;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "approvals")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Approval {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "approval_id")
    private Long approvalId;

    @NotNull(message = "Meeting is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "meeting_id", nullable = false)
    private Meeting meeting;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approver_id")
    private User approver;

    @NotNull(message = "Approval decision is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "decision", nullable = false, length = 30)
    private ApprovalDecision decision;

    @Column(name = "comments", length = 500)
    private String comments;

    @CreationTimestamp
    @Column(name = "decided_at", updatable = false)
    private LocalDateTime decidedAt;
}
