package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.Room;
import Vibol.SEN.meetingManagements.model.enums.RoomStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {
    List<Room> findByStatus(RoomStatus status);
    List<Room> findByCapacityGreaterThanEqual(Integer capacity);
    List<Room> findByStatusAndCapacityGreaterThanEqual(RoomStatus status, Integer capacity);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.roomId = :roomId")
    Optional<Room> findByIdForUpdate(@Param("roomId") Long roomId);
}
