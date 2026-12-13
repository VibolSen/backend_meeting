package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.*;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class DailyDigestAndEscalationScheduler {

    private final MeetingRepository meetingRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final TelegramService telegramService;
    private final SystemSettingService systemSettingService;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a");

    /**
     * Runs every hour at minute 0; dispatches daily agenda digests at the configured send_hour (default 07:00)
     * and checks RSVP/support escalation rules.
     */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void scheduledHourlyCheck() {
        boolean digestEnabled = systemSettingService.getBoolean("digest.enabled", true);
        int sendHour = systemSettingService.getInt("digest.send_hour", 7);
        int currentHour = LocalDateTime.now().getHour();
        String todayStr = LocalDate.now().toString();
        String lastRunDate = systemSettingService.getString("digest.last_run_date", "");

        if (digestEnabled && currentHour == sendHour && !todayStr.equals(lastRunDate)) {
            runDailyAgendaDigests(false);
        }

        boolean escalationEnabled = systemSettingService.getBoolean("escalation.enabled", true);
        if (escalationEnabled) {
            runEscalationChecks();
        }
    }

    @Transactional
    public Map<String, Object> runDailyAgendaDigests(boolean force) {
        LocalDate today = LocalDate.now();
        String todayStr = today.toString();
        String lastRunDate = systemSettingService.getString("digest.last_run_date", "");
        if (!force && todayStr.equals(lastRunDate)) {
            return Map.of("skipped", true, "reason", "Already dispatched today", "date", todayStr);
        }

        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.plusDays(1).atStartOfDay();

        List<Meeting> todaysMeetings = meetingRepository.findAll().stream()
                .filter(m -> m.getStatus() == MeetingStatus.CONFIRMED || m.getStatus() == MeetingStatus.PENDING)
                .filter(m -> !m.getStartTime().isBefore(dayStart) && m.getStartTime().isBefore(dayEnd))
                .sorted((a, b) -> a.getStartTime().compareTo(b.getStartTime()))
                .toList();

        List<User> activeUsers = userRepository.findAll().stream()
                .filter(u -> u.getStatus() != UserStatus.SUSPENDED)
                .toList();

        int usersNotified = 0;
        for (User user : activeUsers) {
            List<Meeting> userMeetings = todaysMeetings.stream()
                    .filter(m -> (m.getOrganizer() != null && m.getOrganizer().getUserId().equals(user.getUserId()))
                            || (m.getAttendees() != null && m.getAttendees().stream().anyMatch(a -> a.getUser().getUserId().equals(user.getUserId())))
                            || (m.getStaffAssignments() != null && m.getStaffAssignments().stream().anyMatch(ms -> ms.getStaff().getUser() != null && ms.getStaff().getUser().getUserId().equals(user.getUserId()))))
                    .toList();

            if (userMeetings.isEmpty()) continue;

            boolean isKm = "km".equalsIgnoreCase(user.getPreferredLanguage());
            StringBuilder sb = new StringBuilder();
            if (isKm) {
                sb.append("🗓 *របៀបវារៈប្រចាំថ្ងៃ (").append(todayStr).append(")*\n");
                sb.append("អ្នកមានកិច្ចប្រជុំចំនួន ").append(userMeetings.size()).append(" ថ្ងៃនេះ៖\n");
                for (Meeting m : userMeetings) {
                    sb.append("• ").append(m.getStartTime().format(TIME_FMT))
                            .append(" - ").append(m.getTitle())
                            .append(" (").append(m.getRoom() != null ? m.getRoom().getName() : "TBA").append(")\n");
                }
            } else {
                sb.append("🗓 *Daily Agenda Digest (").append(todayStr).append(")*\n");
                sb.append("You have ").append(userMeetings.size()).append(" meeting(s) today:\n");
                for (Meeting m : userMeetings) {
                    sb.append("• ").append(m.getStartTime().format(TIME_FMT))
                            .append(" - ").append(m.getTitle())
                            .append(" (").append(m.getRoom() != null ? m.getRoom().getName() : "TBA").append(")\n");
                }
            }

            String summaryText = sb.toString().trim();
            Notification n = Notification.builder()
                    .meeting(userMeetings.get(0))
                    .recipient(user)
                    .type(NotificationType.REMINDER)
                    .channel(NotificationChannel.IN_APP)
                    .message(summaryText)
                    .sentAt(LocalDateTime.now())
                    .status(NotificationStatus.SENT)
                    .build();
            notificationRepository.save(n);

            if (Boolean.TRUE.equals(user.getTelegramNotificationsEnabled())
                    && user.getTelegramChatId() != null && !user.getTelegramChatId().isBlank()) {
                telegramService.sendMessage(user.getTelegramChatId(), summaryText);
            }
            usersNotified++;
        }

        systemSettingService.updateSetting("digest.last_run_date", todayStr, "SCHEDULER");
        return Map.of(
                "date", todayStr,
                "meetingsToday", todaysMeetings.size(),
                "usersNotified", usersNotified
        );
    }

    @Transactional
    public Map<String, Object> runEscalationChecks() {
        LocalDateTime now = LocalDateTime.now();
        int supportLeadHours = Math.max(1, systemSettingService.getInt("escalation.support_lead_hours", 24));
        int rsvpLeadHours = Math.max(1, systemSettingService.getInt("escalation.rsvp_lead_hours", 12));
        int minCapForSupport = systemSettingService.getInt("approval_threshold_capacity", 15);

        List<Meeting> upcoming = meetingRepository.findAll().stream()
                .filter(m -> m.getStatus() == MeetingStatus.CONFIRMED)
                .filter(m -> m.getStartTime().isAfter(now) && m.getStartTime().isBefore(now.plusHours(Math.max(supportLeadHours, rsvpLeadHours))))
                .toList();

        List<User> admins = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.ADMIN && u.getStatus() != UserStatus.SUSPENDED)
                .toList();

        int supportEscalations = 0;
        int rsvpEscalations = 0;
        List<String> alerts = new ArrayList<>();

        for (Meeting m : upcoming) {
            boolean hasSupport = m.getStaffAssignments() != null && !m.getStaffAssignments().isEmpty();
            int roomCap = m.getRoom() != null && m.getRoom().getCapacity() != null ? m.getRoom().getCapacity() : 0;
            boolean needsSupportAlert = m.getStartTime().isBefore(now.plusHours(supportLeadHours))
                    && !hasSupport && roomCap >= minCapForSupport;

            if (needsSupportAlert) {
                for (User admin : admins) {
                    boolean isKm = "km".equalsIgnoreCase(admin.getPreferredLanguage());
                    String msg = isKm
                            ? "⚠️ [ដំឡើងការព្រមាន] កិច្ចប្រជុំ \"" + m.getTitle() + "\" មិនទាន់មានបុគ្គលិកជំនួយ (Support Staff) នៅឡើយទេ!"
                            : "⚠️ [ESCALATION] Meeting \"" + m.getTitle() + "\" starts within " + supportLeadHours + "h in " +
                              (m.getRoom() != null ? m.getRoom().getName() : "room") + " with NO Support Staff assigned.";
                    saveEscalationNotification(m, admin, msg);
                }
                supportEscalations++;
                alerts.add("Support unassigned: " + m.getTitle());
            }

            if (m.getStartTime().isBefore(now.plusHours(rsvpLeadHours)) && m.getAttendees() != null) {
                long pendingCount = m.getAttendees().stream()
                        .filter(a -> a.getResponseStatus() == AttendeeResponseStatus.PENDING)
                        .count();
                if (pendingCount > 0 && m.getOrganizer() != null) {
                    boolean isKm = "km".equalsIgnoreCase(m.getOrganizer().getPreferredLanguage());
                    String msg = isKm
                            ? "⏳ [ការរំលឹក RSVP] កិច្ចប្រជុំ \"" + m.getTitle() + "\" នៅសល់អ្នកចូលរួម " + pendingCount + " នាក់មិនទាន់ឆ្លើយតប។"
                            : "⏳ [RSVP ESCALATION] Meeting \"" + m.getTitle() + "\" starts within " + rsvpLeadHours + "h with " + pendingCount + " pending RSVP(s).";
                    saveEscalationNotification(m, m.getOrganizer(), msg);
                    rsvpEscalations++;
                    alerts.add("Pending RSVPs (" + pendingCount + "): " + m.getTitle());
                }
            }
        }

        return Map.of(
                "checkedMeetings", upcoming.size(),
                "supportEscalations", supportEscalations,
                "rsvpEscalations", rsvpEscalations,
                "alerts", alerts
        );
    }

    private void saveEscalationNotification(Meeting m, User recipient, String msg) {
        notificationRepository.save(Notification.builder()
                .meeting(m)
                .recipient(recipient)
                .type(NotificationType.CHANGE)
                .channel(NotificationChannel.IN_APP)
                .message(msg)
                .sentAt(LocalDateTime.now())
                .status(NotificationStatus.SENT)
                .build());
    }
}
