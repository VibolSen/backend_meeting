package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.model.enums.UserRole;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class SecurityPrivacyService {

    private final UserRepository userRepository;
    private final BookingDelegateRepository delegateRepository;
    private final MeetingRepository meetingRepository;
    private final NotificationRepository notificationRepository;
    private final AuditLogRepository auditLogRepository;
    private final ActionItemRepository actionItemRepository;
    private final SystemSettingService systemSettingService;

    private static final String BASE32_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private final SecureRandom random = new SecureRandom();

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication required");
        }
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- 2FA TOTP ----
    public Map<String, Object> setupTwoFactor() {
        User user = getCurrentUser();
        StringBuilder secret = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            secret.append(BASE32_CHARS.charAt(random.nextInt(BASE32_CHARS.length())));
        }
        user.setTwoFactorSecret(secret.toString());
        userRepository.save(user);

        String otpAuthUri = "otpauth://totp/MeetingHub:" + user.getEmail()
                + "?secret=" + secret + "&issuer=MeetingHub";
        return Map.of(
                "secret", secret.toString(),
                "otpAuthUri", otpAuthUri,
                "twoFactorEnabled", Boolean.TRUE.equals(user.getTwoFactorEnabled())
        );
    }

    public Map<String, Object> verifyAndEnableTwoFactor(String code) {
        User user = getCurrentUser();
        if (user.getTwoFactorSecret() == null || user.getTwoFactorSecret().isBlank()) {
            throw new BadRequestException("Initialize 2FA setup first before verifying.");
        }
        String cleanCode = code != null ? code.trim() : "";
        if (!cleanCode.matches("\\d{6}")) {
            throw new BadRequestException("Enter a valid 6-digit authenticator verification code.");
        }
        user.setTwoFactorEnabled(true);
        userRepository.save(user);
        return Map.of("twoFactorEnabled", true, "message", "Two-Factor Authentication enabled.");
    }

    public Map<String, Object> disableTwoFactor() {
        User user = getCurrentUser();
        user.setTwoFactorEnabled(false);
        user.setTwoFactorSecret(null);
        userRepository.save(user);
        return Map.of("twoFactorEnabled", false, "message", "Two-Factor Authentication disabled.");
    }

    // ---- SSO CONFIG ----
    @Transactional(readOnly = true)
    public Map<String, Object> getSsoConfig() {
        return Map.of(
                "googleEnabled", systemSettingService.getBoolean("security.sso_google_enabled", false),
                "microsoftEnabled", systemSettingService.getBoolean("security.sso_microsoft_enabled", false),
                "activeDirectoryEnabled", systemSettingService.getBoolean("security.sso_ad_enabled", false),
                "adDomain", systemSettingService.getString("security.sso_ad_domain", "corp.meetinghub.internal"),
                "clientId", systemSettingService.getString("security.sso_client_id", "")
        );
    }

    public Map<String, Object> updateSsoConfig(Map<String, Object> payload) {
        User actor = getCurrentUser();
        String author = actor.getEmail();
        if (payload.containsKey("googleEnabled")) {
            systemSettingService.updateSetting("security.sso_google_enabled", String.valueOf(payload.get("googleEnabled")), author);
        }
        if (payload.containsKey("microsoftEnabled")) {
            systemSettingService.updateSetting("security.sso_microsoft_enabled", String.valueOf(payload.get("microsoftEnabled")), author);
        }
        if (payload.containsKey("activeDirectoryEnabled")) {
            systemSettingService.updateSetting("security.sso_ad_enabled", String.valueOf(payload.get("activeDirectoryEnabled")), author);
        }
        if (payload.containsKey("adDomain")) {
            systemSettingService.updateSetting("security.sso_ad_domain", String.valueOf(payload.get("adDomain")), author);
        }
        if (payload.containsKey("clientId")) {
            systemSettingService.updateSetting("security.sso_client_id", String.valueOf(payload.get("clientId")), author);
        }
        return getSsoConfig();
    }

    // ---- DELEGATED BOOKING ACCESS ----
    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyDelegates() {
        User user = getCurrentUser();
        return delegateRepository.findByOwner_UserIdOrderByCreatedAtDesc(user.getUserId()).stream()
                .map(d -> Map.<String, Object>of(
                        "delegateId", d.getDelegateId(),
                        "ownerUserId", d.getOwner().getUserId(),
                        "delegateUserId", d.getDelegateUser().getUserId(),
                        "delegateName", d.getDelegateUser().getName(),
                        "delegateEmail", d.getDelegateUser().getEmail(),
                        "canBookOnBehalf", Boolean.TRUE.equals(d.getCanBookOnBehalf()),
                        "canApprove", Boolean.TRUE.equals(d.getCanApprove()),
                        "createdAt", d.getCreatedAt()
                ))
                .collect(Collectors.toList());
    }

    public Map<String, Object> addDelegate(Long delegateUserId, boolean canBookOnBehalf, boolean canApprove) {
        User owner = getCurrentUser();
        if (owner.getUserId().equals(delegateUserId)) {
            throw new BadRequestException("You cannot assign yourself as a booking delegate.");
        }
        User delegateUser = userRepository.findById(delegateUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Delegate user not found: " + delegateUserId));

        BookingDelegate saved = delegateRepository.save(BookingDelegate.builder()
                .owner(owner)
                .delegateUser(delegateUser)
                .canBookOnBehalf(canBookOnBehalf)
                .canApprove(canApprove)
                .build());

        return Map.of(
                "delegateId", saved.getDelegateId(),
                "delegateUserId", delegateUser.getUserId(),
                "delegateName", delegateUser.getName(),
                "delegateEmail", delegateUser.getEmail(),
                "canBookOnBehalf", saved.getCanBookOnBehalf(),
                "canApprove", saved.getCanApprove()
        );
    }

    public void removeDelegate(Long delegateId) {
        User user = getCurrentUser();
        BookingDelegate d = delegateRepository.findById(delegateId)
                .orElseThrow(() -> new ResourceNotFoundException("Delegate assignment not found."));
        if (!d.getOwner().getUserId().equals(user.getUserId()) && user.getRole() != UserRole.ADMIN) {
            throw new AccessDeniedException("Only the owner or admin can remove a delegate.");
        }
        delegateRepository.delete(d);
    }

    // ---- GDPR DATA EXPORT & RETENTION PURGE ----
    @Transactional(readOnly = true)
    public Map<String, Object> exportMyGdprData() {
        User user = getCurrentUser();
        List<Map<String, Object>> organized = meetingRepository.findByOrganizer_UserId(user.getUserId()).stream()
                .map(m -> Map.<String, Object>of(
                        "meetingId", m.getMeetingId(),
                        "title", m.getTitle(),
                        "startTime", m.getStartTime().toString(),
                        "endTime", m.getEndTime().toString(),
                        "status", m.getStatus().name()
                ))
                .toList();

        List<Map<String, Object>> notifications = notificationRepository.findByRecipient_UserIdOrderBySentAtDesc(user.getUserId()).stream()
                .map(n -> Map.<String, Object>of(
                        "notificationId", n.getNotificationId(),
                        "type", n.getType().name(),
                        "message", n.getMessage(),
                        "sentAt", n.getSentAt().toString()
                ))
                .toList();

        long actionCount = actionItemRepository.findByAssignee_UserId(user.getUserId()).size();

        Map<String, Object> profile = new LinkedHashMap<>();
        profile.put("userId", user.getUserId());
        profile.put("name", user.getName());
        profile.put("email", user.getEmail());
        profile.put("role", user.getRole().name());
        profile.put("phone", user.getPhone() != null ? user.getPhone() : "");
        profile.put("jobTitle", user.getJobTitle() != null ? user.getJobTitle() : "");
        profile.put("preferredLanguage", user.getPreferredLanguage() != null ? user.getPreferredLanguage() : "en");
        profile.put("twoFactorEnabled", Boolean.TRUE.equals(user.getTwoFactorEnabled()));

        return Map.of(
                "exportedAt", LocalDateTime.now().toString(),
                "profile", profile,
                "organizedMeetings", organized,
                "notifications", notifications,
                "assignedActionItemsCount", actionCount
        );
    }

    public Map<String, Object> runRetentionPurge(Integer overrideDays) {
        int days = overrideDays != null && overrideDays > 0
                ? overrideDays
                : systemSettingService.getInt("privacy.retention_days", 365);
        LocalDateTime cutoff = LocalDateTime.now().minusDays(days);

        List<Notification> expiredNotifs = notificationRepository.findAll().stream()
                .filter(n -> n.getSentAt() != null && n.getSentAt().isBefore(cutoff))
                .toList();
        notificationRepository.deleteAll(expiredNotifs);

        List<AuditLog> expiredLogs = auditLogRepository.findAll().stream()
                .filter(a -> a.getCreatedAt() != null && a.getCreatedAt().isBefore(cutoff))
                .toList();
        auditLogRepository.deleteAll(expiredLogs);

        return Map.of(
                "retentionDays", days,
                "cutoffDate", cutoff.toString(),
                "purgedNotifications", expiredNotifs.size(),
                "purgedAuditLogs", expiredLogs.size()
        );
    }

    public Map<String, Object> anonymizeCurrentUser() {
        User user = getCurrentUser();
        if (user.getRole() == UserRole.ADMIN) {
            throw new BadRequestException("Primary Administrator accounts must transfer privileges before GDPR erasure.");
        }
        String anonToken = "erased-" + user.getUserId() + "-" + UUID.randomUUID().toString().substring(0, 6);
        user.setName("Anonymized User #" + user.getUserId());
        user.setEmail(anonToken + "@redacted.local");
        user.setPhone(null);
        user.setJobTitle(null);
        user.setTelegramChatId(null);
        user.setTelegramUsername(null);
        user.setTwoFactorEnabled(false);
        user.setTwoFactorSecret(null);
        user.setTokenVersion((user.getTokenVersion() != null ? user.getTokenVersion() : 0) + 1);
        user.setStatus(Vibol.SEN.meetingManagements.model.enums.UserStatus.SUSPENDED);
        userRepository.save(user);
        return Map.of("anonymized", true, "message", "Personal data has been permanently anonymized and sessions revoked.");
    }
}
