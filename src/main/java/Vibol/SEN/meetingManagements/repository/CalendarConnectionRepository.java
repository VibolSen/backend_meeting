package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.CalendarConnection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CalendarConnectionRepository extends JpaRepository<CalendarConnection, Long> {
    List<CalendarConnection> findByUser_UserIdOrderByCreatedAtDesc(Long userId);
    Optional<CalendarConnection> findByUser_UserIdAndProvider(Long userId, String provider);
}
