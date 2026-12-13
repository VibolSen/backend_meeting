package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.AgendaItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AgendaItemRepository extends JpaRepository<AgendaItem, Long> {
    List<AgendaItem> findByMeeting_MeetingIdOrderByOrderIndexAscAgendaItemIdAsc(Long meetingId);
}
