package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.NotificationResponse;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.Notification;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.model.enums.NotificationChannel;
import Vibol.SEN.meetingManagements.model.enums.NotificationStatus;
import Vibol.SEN.meetingManagements.model.enums.NotificationType;
import Vibol.SEN.meetingManagements.repository.NotificationRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final TelegramService telegramService;

    private void assertSelfOrAdmin(Long targetUserId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return;
        }
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (isAdmin) {
            return;
        }
        User currentUser = userRepository.findByEmail(auth.getName()).orElse(null);
        if (currentUser == null || !currentUser.getUserId().equals(targetUserId)) {
            throw new AccessDeniedException("You can only access your own notifications.");
        }
    }

    public NotificationResponse createNotification(Meeting meeting, User recipient, NotificationType type, String message) {
        Notification notification = Notification.builder()
                .meeting(meeting)
                .recipient(recipient)
                .type(type)
                .channel(NotificationChannel.IN_APP)
                .message(message)
                .sentAt(LocalDateTime.now())
                .status(NotificationStatus.SENT)
                .build();

        Notification saved = notificationRepository.save(notification);
        log.info("Notification [{}] sent to user {}: {}", type, recipient != null ? recipient.getEmail() : "N/A", message);

        // Multi-Channel Dispatch: Forward to Telegram if recipient has linked Chat ID
        if (recipient != null && Boolean.TRUE.equals(recipient.getTelegramNotificationsEnabled())
                && recipient.getTelegramChatId() != null && !recipient.getTelegramChatId().isBlank()) {
            Integer leadMinutes = recipient.getTelegramReminderMinutes() != null ? recipient.getTelegramReminderMinutes() : 10;
            String lang = recipient.getPreferredLanguage() != null ? recipient.getPreferredLanguage() : "en";
            telegramService.sendDirectNotification(recipient.getTelegramChatId(), type, meeting, leadMinutes, message, lang);
        }

        return mapToResponse(saved);
    }

    public void broadcastMeetingNotification(Meeting meeting, NotificationType type, String message) {
        if (meeting.getOrganizer() != null) {
            createNotification(meeting, meeting.getOrganizer(), type, message);
        }

        if (meeting.getAttendees() != null) {
            meeting.getAttendees().forEach(attendee -> {
                if (attendee.getUser() != null &&
                        (meeting.getOrganizer() == null || !attendee.getUser().getUserId().equals(meeting.getOrganizer().getUserId()))) {
                    createNotification(meeting, attendee.getUser(), type, message);
                }
            });
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getUserNotifications(Long userId) {
        assertSelfOrAdmin(userId);
        return notificationRepository.findByRecipient_UserIdOrderBySentAtDesc(userId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public void markNotificationStatus(Long notificationId, NotificationStatus status) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found with ID: " + notificationId));
        if (notification.getRecipient() != null) {
            assertSelfOrAdmin(notification.getRecipient().getUserId());
        }
        notification.setStatus(status);
        notificationRepository.save(notification);
    }

    public void markAllAsRead(Long userId) {
        assertSelfOrAdmin(userId);
        List<Notification> unreadList = notificationRepository.findByRecipient_UserIdAndStatusNot(userId, NotificationStatus.READ);
        unreadList.forEach(n -> n.setStatus(NotificationStatus.READ));
        notificationRepository.saveAll(unreadList);
    }

    public NotificationResponse mapToResponse(Notification notification) {
        return NotificationResponse.builder()
                .notificationId(notification.getNotificationId())
                .meetingId(notification.getMeeting() != null ? notification.getMeeting().getMeetingId() : null)
                .meetingTitle(notification.getMeeting() != null ? notification.getMeeting().getTitle() : null)
                .recipientId(notification.getRecipient() != null ? notification.getRecipient().getUserId() : null)
                .recipientName(notification.getRecipient() != null ? notification.getRecipient().getName() : null)
                .type(notification.getType())
                .channel(notification.getChannel() != null ? notification.getChannel() : NotificationChannel.IN_APP)
                .message(notification.getMessage())
                .sentAt(notification.getSentAt())
                .status(notification.getStatus())
                .build();
    }
}
