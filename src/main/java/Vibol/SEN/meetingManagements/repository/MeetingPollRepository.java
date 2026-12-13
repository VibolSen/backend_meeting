package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.MeetingPoll;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeetingPollRepository extends JpaRepository<MeetingPoll, Long> {
    List<MeetingPoll> findByMeeting_MeetingIdOrderByCreatedAtDesc(Long meetingId);
}
