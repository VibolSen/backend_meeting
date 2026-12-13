package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.VisitorPass;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface VisitorPassRepository extends JpaRepository<VisitorPass, Long> {
    List<VisitorPass> findAllByOrderByVisitDateDescCreatedAtDesc();
    List<VisitorPass> findByVisitDateOrderByCreatedAtDesc(LocalDate visitDate);
    List<VisitorPass> findByStatusOrderByCheckedInAtDesc(String status);
}
