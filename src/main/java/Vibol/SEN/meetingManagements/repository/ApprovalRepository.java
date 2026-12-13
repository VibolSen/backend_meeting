package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.Approval;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApprovalRepository extends JpaRepository<Approval, Long> {
    List<Approval> findByMeeting_MeetingIdOrderByDecidedAtDesc(Long meetingId);
}
