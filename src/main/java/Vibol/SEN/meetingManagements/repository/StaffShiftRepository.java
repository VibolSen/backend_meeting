package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.StaffShift;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface StaffShiftRepository extends JpaRepository<StaffShift, Long> {
    List<StaffShift> findAllByOrderByShiftDateDesc();
    List<StaffShift> findByStaff_StaffIdOrderByShiftDateDesc(Long staffId);
    List<StaffShift> findByShiftDateAndShiftType(LocalDate shiftDate, String shiftType);
}
