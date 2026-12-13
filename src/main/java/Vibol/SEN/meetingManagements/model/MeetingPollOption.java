package Vibol.SEN.meetingManagements.model;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Entity
@Table(name = "meeting_poll_options")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MeetingPollOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "option_id")
    private Long optionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "poll_id", nullable = false)
    private MeetingPoll poll;

    @NotBlank(message = "Option text is required")
    @Column(name = "option_text", nullable = false, length = 200)
    private String optionText;

    @Column(name = "votes_count", nullable = false)
    @Builder.Default
    private Integer votesCount = 0;
}
