package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.EventGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EventGroupRepository extends JpaRepository<EventGroup, Long> {
    List<EventGroup> findAllByOrderByStartTimeDesc();
}
