package Vibol.SEN.meetingManagements.dto;

import Vibol.SEN.meetingManagements.model.enums.ApprovalDecision;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApprovalResponse {
    private Long approvalId;
    private Long meetingId;
    private Long approverId;
    private String approverName;
    private String approverEmail;
    private ApprovalDecision decision;
    private String comments;
    private LocalDateTime decidedAt;
}
