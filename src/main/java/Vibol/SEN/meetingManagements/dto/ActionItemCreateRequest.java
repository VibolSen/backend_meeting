package Vibol.SEN.meetingManagements.dto;

import Vibol.SEN.meetingManagements.model.enums.TaskType;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActionItemCreateRequest {
    private Long assigneeId;
    private Long staffId;
    private TaskType taskType;

    @NotBlank(message = "Task description is required")
    private String taskDescription;

    private LocalDate dueDate;
}
