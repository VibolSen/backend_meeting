package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.EquipmentCheckout;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EquipmentCheckoutRepository extends JpaRepository<EquipmentCheckout, Long> {
    List<EquipmentCheckout> findAllByOrderByCheckedOutAtDesc();
    List<EquipmentCheckout> findByStatusOrderByCheckedOutAtDesc(String status);
}
