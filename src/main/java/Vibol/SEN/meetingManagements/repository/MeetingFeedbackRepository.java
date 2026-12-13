package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.MeetingFeedback;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MeetingFeedbackRepository extends JpaRepository<MeetingFeedback, Long> {
    List<MeetingFeedback> findByMeeting_MeetingIdOrderBySubmittedAtDesc(Long meetingId);
    Optional<MeetingFeedback> findByMeeting_MeetingIdAndUser_UserId(Long meetingId, Long userId);
}
