package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.CateringOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CateringOrderRepository extends JpaRepository<CateringOrder, Long> {
    List<CateringOrder> findAllByOrderByCreatedAtDesc();
    List<CateringOrder> findByMeeting_MeetingIdOrderByCreatedAtDesc(Long meetingId);
    boolean existsByVendor_VendorId(Long vendorId);
}
