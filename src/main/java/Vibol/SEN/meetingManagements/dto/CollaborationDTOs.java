package Vibol.SEN.meetingManagements.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class CollaborationDTOs {

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class MeetingTemplateDTO {
        private Long templateId;
        @NotBlank(message = "Template name is required")
        private String name;
        private String description;
        private String defaultPurpose;
        private Integer defaultDurationMinutes;
        private Integer minCapacity;
        private String defaultAgendaItems;
        private String defaultMaterialNames;
        private String createdByName;
        private LocalDateTime createdAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class AgendaItemDTO {
        private Long agendaItemId;
        private Long meetingId;
        @NotBlank(message = "Agenda title is required")
        private String title;
        @Min(1)
        private Integer durationMinutes;
        private String presenterName;
        private Integer orderIndex;
        private String notes;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PollCreateRequest {
        @NotBlank(message = "Poll question is required")
        private String question;
        @NotEmpty(message = "At least two options are required")
        private List<String> options;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PollOptionDTO {
        private Long optionId;
        private String optionText;
        private Integer votesCount;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class PollDTO {
        private Long pollId;
        private Long meetingId;
        private String question;
        private String createdByName;
        private Boolean isClosed;
        private LocalDateTime createdAt;
        private Long userVotedOptionId;
        private Integer totalVotes;
        @Builder.Default
        private List<PollOptionDTO> options = new ArrayList<>();
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FeedbackRequest {
        @Min(1) @Max(5)
        private Integer rating;
        private String comments;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FeedbackItemDTO {
        private Long feedbackId;
        private Long userId;
        private String userName;
        private Integer rating;
        private String comments;
        private LocalDateTime submittedAt;
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class FeedbackSummaryDTO {
        private Double averageRating;
        private Integer totalResponses;
        @Builder.Default
        private List<FeedbackItemDTO> items = new ArrayList<>();
    }

    @Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
    public static class ChatMessageDTO {
        private Long messageId;
        private Long meetingId;
        private Long senderUserId;
        private String senderName;
        private String senderRole;
        @NotBlank(message = "Message content is required")
        private String content;
        private LocalDateTime createdAt;
    }
}
