package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "webhook_endpoints")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebhookEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "webhook_id")
    private Long webhookId;

    @NotBlank
    @Column(name = "name", nullable = false, length = 120)
    private String name;

    @NotBlank
    @Column(name = "target_url", nullable = false, length = 400)
    private String targetUrl;

    @Column(name = "events_csv", length = 250)
    @Builder.Default
    private String eventsCsv = "meeting.created,meeting.cancelled,visitor.checked_in";

    @Column(name = "secret_token", length = 100)
    private String secretToken;

    @Column(name = "active")
    @Builder.Default
    private Boolean active = true;

    @Column(name = "last_status", length = 100)
    private String lastStatus;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
