package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.EnterpriseDTOs.*;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class EnterpriseAnalyticsService {

    private final MeetingRepository meetingRepository;
    private final DepartmentRepository departmentRepository;
    private final CateringOrderRepository cateringOrderRepository;
    private final UserRepository userRepository;
    private final SystemSettingService systemSettingService;
    private final ScheduledReportRepository scheduledReportRepository;

    @Transactional(readOnly = true)
    public CostChargebackReportDTO getCostChargebackReport(LocalDateTime start, LocalDateTime end) {
        LocalDateTime effectiveStart = start != null ? start : LocalDate.now().minusDays(30).atStartOfDay();
        LocalDateTime effectiveEnd = end != null ? end : LocalDateTime.now().plusDays(1);
        double attendeeHourlyRate = Double.parseDouble(
                systemSettingService.getString("analytics.avg_attendee_hourly_rate", "28.0")
        );

        List<Meeting> meetings = meetingRepository.findByStartTimeBetween(effectiveStart, effectiveEnd).stream()
                .filter(m -> m.getStatus() == MeetingStatus.CONFIRMED || m.getStatus() == MeetingStatus.COMPLETED)
                .toList();

        Map<Long, Double> cateringByMeeting = cateringOrderRepository.findAll().stream()
                .filter(o -> !"CANCELLED".equalsIgnoreCase(o.getStatus()) && o.getMeeting() != null)
                .collect(Collectors.groupingBy(
                        o -> o.getMeeting().getMeetingId(),
                        Collectors.summingDouble(o -> o.getEstimatedCost() != null ? o.getEstimatedCost() : 0.0)
                ));

        Map<String, DepartmentCostDTO> deptTotals = new LinkedHashMap<>();
        for (Department d : departmentRepository.findAll()) {
            deptTotals.put(d.getName(), DepartmentCostDTO.builder()
                    .departmentId(d.getDepartmentId())
                    .departmentName(d.getName())
                    .meetingCount(0)
                    .totalHours(0.0)
                    .monthlyHourQuota(d.getMonthlyHourQuota() != null ? d.getMonthlyHourQuota() : 200.0)
                    .monthlyBudgetQuota(d.getMonthlyBudgetQuota() != null ? d.getMonthlyBudgetQuota() : 5000.0)
                    .roomCost(0.0)
                    .cateringCost(0.0)
                    .laborCost(0.0)
                    .totalCost(0.0)
                    .build());
        }

        double totalRoom = 0.0;
        double totalCatering = 0.0;
        double totalLabor = 0.0;

        for (Meeting m : meetings) {
            double hours = Math.max(0.25, Duration.between(m.getStartTime(), m.getEndTime()).toMinutes() / 60.0);
            double rate = m.getRoom() != null && m.getRoom().getHourlyRate() != null ? m.getRoom().getHourlyRate() : 25.0;
            double roomCost = hours * rate;
            double catCost = cateringByMeeting.getOrDefault(m.getMeetingId(), 0.0);
            int headcount = 1 + (m.getAttendees() != null ? m.getAttendees().size() : 0);
            double laborCost = hours * headcount * attendeeHourlyRate;

            totalRoom += roomCost;
            totalCatering += catCost;
            totalLabor += laborCost;

            String deptName = (m.getOrganizer() != null && m.getOrganizer().getDepartment() != null)
                    ? m.getOrganizer().getDepartment().getName()
                    : "General Operations";

            DepartmentCostDTO acc = deptTotals.computeIfAbsent(deptName, k -> DepartmentCostDTO.builder()
                    .departmentName(k)
                    .meetingCount(0)
                    .totalHours(0.0)
                    .monthlyHourQuota(200.0)
                    .monthlyBudgetQuota(5000.0)
                    .roomCost(0.0)
                    .cateringCost(0.0)
                    .laborCost(0.0)
                    .totalCost(0.0)
                    .build());

            acc.setMeetingCount(acc.getMeetingCount() + 1);
            acc.setTotalHours(round2(acc.getTotalHours() + hours));
            acc.setRoomCost(round2(acc.getRoomCost() + roomCost));
            acc.setCateringCost(round2(acc.getCateringCost() + catCost));
            acc.setLaborCost(round2(acc.getLaborCost() + laborCost));
            acc.setTotalCost(round2(acc.getTotalCost() + roomCost + catCost + laborCost));
        }

        double grand = totalRoom + totalCatering + totalLabor;
        double avg = meetings.isEmpty() ? 0.0 : grand / meetings.size();

        List<DepartmentCostDTO> deptList = new ArrayList<>(deptTotals.values());
        deptList.sort((a, b) -> Double.compare(b.getTotalCost(), a.getTotalCost()));

        return CostChargebackReportDTO.builder()
                .totalRoomCost(round2(totalRoom))
                .totalCateringCost(round2(totalCatering))
                .totalLaborCost(round2(totalLabor))
                .grandTotalCost(round2(grand))
                .avgCostPerMeeting(round2(avg))
                .departments(deptList)
                .build();
    }

    @Transactional(readOnly = true)
    public List<EmployeeMeetingLoadDTO> getEmployeeMeetingLoad(LocalDateTime start, LocalDateTime end) {
        LocalDateTime effectiveStart = start != null ? start : LocalDate.now().minusDays(30).atStartOfDay();
        LocalDateTime effectiveEnd = end != null ? end : LocalDateTime.now().plusDays(7);
        double weeks = Math.max(1.0, Duration.between(effectiveStart, effectiveEnd).toDays() / 7.0);

        List<Meeting> meetings = meetingRepository.findByStartTimeBetween(effectiveStart, effectiveEnd).stream()
                .filter(m -> m.getStatus() == MeetingStatus.CONFIRMED || m.getStatus() == MeetingStatus.COMPLETED)
                .toList();

        List<User> users = userRepository.findAll();
        List<EmployeeMeetingLoadDTO> list = new ArrayList<>();

        for (User u : users) {
            List<Meeting> userMeetings = meetings.stream()
                    .filter(m -> (m.getOrganizer() != null && m.getOrganizer().getUserId().equals(u.getUserId()))
                            || (m.getAttendees() != null && m.getAttendees().stream().anyMatch(a -> a.getUser().getUserId().equals(u.getUserId()))))
                    .sorted((a, b) -> a.getStartTime().compareTo(b.getStartTime()))
                    .toList();

            double hours = userMeetings.stream()
                    .mapToDouble(m -> Math.max(0.25, Duration.between(m.getStartTime(), m.getEndTime()).toMinutes() / 60.0))
                    .sum();

            int backToBack = 0;
            for (int i = 1; i < userMeetings.size(); i++) {
                long gapMin = Duration.between(userMeetings.get(i - 1).getEndTime(), userMeetings.get(i).getStartTime()).toMinutes();
                if (gapMin >= 0 && gapMin <= 15) {
                    backToBack++;
                }
            }

            double avgPerWeek = hours / weeks;
            String status = avgPerWeek >= 20 ? "OVERLOADED" : avgPerWeek >= 12 ? "HIGH" : "HEALTHY";

            list.add(EmployeeMeetingLoadDTO.builder()
                    .userId(u.getUserId())
                    .name(u.getName())
                    .email(u.getEmail())
                    .departmentName(u.getDepartment() != null ? u.getDepartment().getName() : "Unassigned")
                    .totalMeetings(userMeetings.size())
                    .totalHours(round2(hours))
                    .avgHoursPerWeek(round2(avgPerWeek))
                    .backToBackCount(backToBack)
                    .loadStatus(status)
                    .build());
        }

        list.sort((a, b) -> Double.compare(b.getTotalHours(), a.getTotalHours()));
        return list;
    }

    @Transactional(readOnly = true)
    public String exportCostChargebackCsv(LocalDateTime start, LocalDateTime end) {
        CostChargebackReportDTO report = getCostChargebackReport(start, end);
        StringBuilder sb = new StringBuilder();
        sb.append("Department,Meetings,Booked Hours,Hour Quota,Room Cost ($),Catering Cost ($),Labor Cost ($),Total Chargeback ($),Budget Quota ($)\n");
        for (DepartmentCostDTO d : report.getDepartments()) {
            sb.append("\"").append(d.getDepartmentName().replace("\"", "\"\"")).append("\",")
                    .append(d.getMeetingCount()).append(",")
                    .append(d.getTotalHours()).append(",")
                    .append(d.getMonthlyHourQuota()).append(",")
                    .append(d.getRoomCost()).append(",")
                    .append(d.getCateringCost()).append(",")
                    .append(d.getLaborCost()).append(",")
                    .append(d.getTotalCost()).append(",")
                    .append(d.getMonthlyBudgetQuota()).append("\n");
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<ScheduledReport> getAllScheduledReports() {
        return scheduledReportRepository.findAllByOrderByCreatedAtDesc();
    }

    public ScheduledReport createScheduledReport(ScheduledReport req) {
        req.setReportId(null);
        return scheduledReportRepository.save(req);
    }

    public ScheduledReport runScheduledReport(Long reportId) {
        ScheduledReport sr = scheduledReportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Scheduled report not found: " + reportId));
        sr.setLastSentAt(LocalDateTime.now());
        return scheduledReportRepository.save(sr);
    }

    public void deleteScheduledReport(Long reportId) {
        scheduledReportRepository.deleteById(reportId);
    }

    private double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }
}
