package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "policy_rules")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PolicyRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "rule_id")
    private Long ruleId;

    @NotBlank(message = "Rule name is required")
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @NotBlank(message = "Condition type is required")
    @Column(name = "condition_type", nullable = false, length = 60)
    private String conditionType; // MIN_ADVANCE_HOURS, MAX_DURATION_MINUTES, REQUIRE_PURPOSE_ABOVE_COST, BLOCK_WEEKEND

    @Column(name = "rule_value", length = 100)
    private String ruleValue;

    @Column(name = "action", nullable = false, length = 30)
    @Builder.Default
    private String action = "REQUIRE_APPROVAL"; // WARN, REQUIRE_APPROVAL, BLOCK

    @Column(name = "is_enabled")
    @Builder.Default
    private Boolean isEnabled = true;

    @org.hibernate.annotations.CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}
