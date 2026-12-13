package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.BookingDelegate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BookingDelegateRepository extends JpaRepository<BookingDelegate, Long> {
    List<BookingDelegate> findByOwner_UserIdOrderByCreatedAtDesc(Long ownerId);
    List<BookingDelegate> findByDelegateUser_UserIdOrderByCreatedAtDesc(Long delegateId);
}
