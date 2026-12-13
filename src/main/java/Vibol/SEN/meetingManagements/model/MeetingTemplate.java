package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "meeting_templates")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeetingTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "template_id")
    private Long templateId;

    @NotBlank(message = "Template name is required")
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "default_purpose", columnDefinition = "TEXT")
    private String defaultPurpose;

    @Column(name = "default_duration_minutes", nullable = false)
    @Builder.Default
    private Integer defaultDurationMinutes = 30;

    @Column(name = "min_capacity")
    @Builder.Default
    private Integer minCapacity = 4;

    @Column(name = "default_agenda_items", columnDefinition = "TEXT")
    private String defaultAgendaItems;

    @Column(name = "default_material_names", length = 500)
    private String defaultMaterialNames;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id")
    private User createdBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
