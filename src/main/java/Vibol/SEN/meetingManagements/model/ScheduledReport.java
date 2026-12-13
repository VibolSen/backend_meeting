package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "scheduled_reports")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScheduledReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long reportId;

    @NotBlank
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "report_type", nullable = false, length = 50)
    private String reportType; // COST_CHARGEBACK, MEETING_LOAD, FACILITY_UTILIZATION

    @Column(name = "format", nullable = false, length = 20)
    @Builder.Default
    private String format = "CSV_EXCEL"; // CSV_EXCEL, PDF_PRINT

    @Column(name = "frequency", nullable = false, length = 20)
    @Builder.Default
    private String frequency = "WEEKLY"; // DAILY, WEEKLY, MONTHLY

    @Column(name = "recipient_email", length = 150)
    private String recipientEmail;

    @Column(name = "last_sent_at")
    private LocalDateTime lastSentAt;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
