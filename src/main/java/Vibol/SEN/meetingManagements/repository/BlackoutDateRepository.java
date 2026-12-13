package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.BlackoutDate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface BlackoutDateRepository extends JpaRepository<BlackoutDate, Long> {

    List<BlackoutDate> findAllByOrderByStartDateTimeAsc();

    @Query("SELECT b FROM BlackoutDate b " +
           "WHERE b.startDateTime < :endTime AND b.endDateTime > :startTime " +
           "AND (b.room IS NULL OR b.room.roomId = :roomId) " +
           "AND (b.siteName IS NULL OR b.siteName = '' OR b.siteName = :siteName)")
    List<BlackoutDate> findOverlappingBlackouts(
            @Param("roomId") Long roomId,
            @Param("siteName") String siteName,
            @Param("startTime") LocalDateTime startTime,
            @Param("endTime") LocalDateTime endTime
    );
}
