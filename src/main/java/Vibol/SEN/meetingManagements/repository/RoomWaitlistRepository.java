package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.RoomWaitlist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface RoomWaitlistRepository extends JpaRepository<RoomWaitlist, Long> {
    List<RoomWaitlist> findByOrderByCreatedAtDesc();
    List<RoomWaitlist> findByRequester_UserIdOrderByCreatedAtDesc(Long requesterId);
    List<RoomWaitlist> findByRoom_RoomIdAndStatusAndStartTimeLessThanAndEndTimeGreaterThanOrderByCreatedAtAsc(
            Long roomId, String status, LocalDateTime endTime, LocalDateTime startTime
    );
}
