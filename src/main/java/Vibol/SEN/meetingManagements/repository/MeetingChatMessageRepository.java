package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.MeetingChatMessage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MeetingChatMessageRepository extends JpaRepository<MeetingChatMessage, Long> {
    List<MeetingChatMessage> findByMeeting_MeetingIdOrderByCreatedAtAsc(Long meetingId);
}
