package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.HousekeepingTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HousekeepingTaskRepository extends JpaRepository<HousekeepingTask, Long> {
    List<HousekeepingTask> findAllByOrderByCreatedAtDesc();
    List<HousekeepingTask> findByAssignedStaff_StaffIdOrderByCreatedAtDesc(Long staffId);
}
