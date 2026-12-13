package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.ActionItemDTO;
import Vibol.SEN.meetingManagements.dto.MeetingCreateRequest;
import Vibol.SEN.meetingManagements.dto.MeetingResponse;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.Room;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.model.enums.ActionItemStatus;
import Vibol.SEN.meetingManagements.model.enums.AttendeeResponseStatus;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import Vibol.SEN.meetingManagements.repository.RoomRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class TelegramBotCommandService {

    private final TelegramService telegramService;
    private final UserRepository userRepository;
    private final RoomRepository roomRepository;
    private final MeetingRepository meetingRepository;
    private final MeetingService meetingService;
    private final ActionItemService actionItemService;

    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    @Transactional
    public Map<String, Object> processWebhookUpdate(Map<String, Object> update) {
        if (update == null) {
            return Map.of("ok", true, "reply", "Empty update");
        }

        if (update.containsKey("callback_query")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> cq = (Map<String, Object>) update.get("callback_query");
            return handleCallbackQuery(cq);
        }

        if (update.containsKey("message")) {
            @SuppressWarnings("unchecked")
            Map<String, Object> msg = (Map<String, Object>) update.get("message");
            return handleTextMessage(msg);
        }

        return Map.of("ok", true, "reply", "Ignored update type");
    }

    private Map<String, Object> handleTextMessage(Map<String, Object> msg) {
        if (msg == null) return Map.of("ok", true);
        @SuppressWarnings("unchecked")
        Map<String, Object> chat = (Map<String, Object>) msg.get("chat");
        String chatId = chat != null && chat.get("id") != null ? String.valueOf(chat.get("id")) : null;
        String text = msg.get("text") != null ? msg.get("text").toString().trim() : "";

        if (chatId == null || text.isEmpty()) {
            return Map.of("ok", true, "reply", "No chatId or text");
        }

        User user = userRepository.findByTelegramChatId(chatId).orElse(null);
        String lower = text.toLowerCase();
        String reply;
        List<List<Map<String, String>>> keyboard = null;

        try {
            if (user != null) {
                setAuthContext(user);
            }

            if (lower.startsWith("/start") || lower.startsWith("/help")) {
                reply = buildHelpMessage(chatId, user);
            } else if (user == null) {
                reply = "⚠️ Your Telegram Chat ID (`" + chatId + "`) is not linked to an MMS account.\n" +
                        "Open **Settings → Notifications** in MeetingHub and enter `" + chatId + "` as your Chat ID.";
            } else if (lower.startsWith("/status") || lower.startsWith("/meetings")) {
                Map<String, Object> res = buildStatusResponse(user);
                reply = (String) res.get("reply");
                @SuppressWarnings("unchecked")
                List<List<Map<String, String>>> kb = (List<List<Map<String, String>>>) res.get("keyboard");
                keyboard = kb;
            } else if (lower.startsWith("/tasks")) {
                Map<String, Object> res = buildTasksResponse(user);
                reply = (String) res.get("reply");
                @SuppressWarnings("unchecked")
                List<List<Map<String, String>>> kb = (List<List<Map<String, String>>>) res.get("keyboard");
                keyboard = kb;
            } else if (lower.startsWith("/book")) {
                reply = handleBookCommand(user, text);
            } else if (lower.startsWith("/rsvp")) {
                reply = handleRsvpCommand(user, text);
            } else if (lower.startsWith("/cancel")) {
                reply = handleCancelCommand(user, text);
            } else {
                reply = "🤖 Unknown command. Send `/help` to view available MMS commands.";
            }
        } catch (Exception ex) {
            reply = "❌ Error: " + (ex.getMessage() != null ? ex.getMessage() : "Could not process command");
        } finally {
            SecurityContextHolder.clearContext();
        }

        if (keyboard != null && !keyboard.isEmpty()) {
            telegramService.sendMessageWithInlineKeyboard(chatId, reply, keyboard);
        } else {
            telegramService.sendMessage(chatId, reply);
        }

        return Map.of("ok", true, "chatId", chatId, "reply", reply);
    }

    private Map<String, Object> handleCallbackQuery(Map<String, Object> cq) {
        String callbackId = cq.get("id") != null ? String.valueOf(cq.get("id")) : "";
        String data = cq.get("data") != null ? String.valueOf(cq.get("data")) : "";
        @SuppressWarnings("unchecked")
        Map<String, Object> message = (Map<String, Object>) cq.get("message");
        @SuppressWarnings("unchecked")
        Map<String, Object> chat = message != null ? (Map<String, Object>) message.get("chat") : null;
        String chatId = chat != null && chat.get("id") != null ? String.valueOf(chat.get("id")) : null;

        User user = chatId != null ? userRepository.findByTelegramChatId(chatId).orElse(null) : null;
        if (user == null) {
            telegramService.answerCallbackQuery(callbackId, "Account not linked.");
            return Map.of("ok", false, "reply", "Unlinked chat");
        }

        String feedback = "Action completed";
        try {
            setAuthContext(user);
            String[] parts = data.split(":");
            if (parts.length >= 2) {
                String action = parts[0];
                Long targetId = Long.parseLong(parts[1]);

                if ("rsvp".equals(action) && parts.length >= 3) {
                    AttendeeResponseStatus status = AttendeeResponseStatus.valueOf(parts[2]);
                    meetingService.updateAttendeeStatus(targetId, user.getUserId(), status);
                    feedback = "RSVP updated to " + status;
                } else if ("checkin".equals(action)) {
                    meetingService.checkInMeeting(targetId);
                    feedback = "Checked in to meeting #" + targetId;
                } else if ("cancel".equals(action)) {
                    meetingService.cancelMeeting(targetId, "Cancelled via Telegram Bot");
                    feedback = "Meeting #" + targetId + " cancelled";
                } else if ("task".equals(action) && parts.length >= 3) {
                    ActionItemStatus status = ActionItemStatus.valueOf(parts[2]);
                    ActionItemDTO updated = actionItemService.updateStatus(targetId, status);
                    feedback = "Task marked " + updated.getStatus();
                }
            }
        } catch (Exception ex) {
            feedback = "Failed: " + ex.getMessage();
        } finally {
            SecurityContextHolder.clearContext();
        }

        telegramService.answerCallbackQuery(callbackId, feedback);
        if (chatId != null) {
            telegramService.sendMessage(chatId, "✅ " + feedback);
        }
        return Map.of("ok", true, "reply", feedback);
    }

    private String buildHelpMessage(String chatId, User user) {
        String identity = user != null
                ? "Linked as *" + user.getName() + "* (" + user.getRole() + ")"
                : "Not linked yet — add Chat ID `" + chatId + "` in Settings → Notifications";

        return "🤖 *MMS Interactive Telegram Assistant*\n" +
                identity + "\n\n" +
                "*Available Commands:*\n" +
                "• `/status` — Today's & upcoming meetings with quick buttons\n" +
                "• `/book <RoomID> <HH:mm-HH:mm> <Title>` — Quick book today\n" +
                "• `/rsvp <MeetingID> <accept|decline>` — Respond to invite\n" +
                "• `/cancel <MeetingID>` — Cancel your organized meeting\n" +
                "• `/tasks` — List open tasks with status buttons\n" +
                "• `/help` — Show this menu";
    }

    private Map<String, Object> buildStatusResponse(User user) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime endOfTomorrow = LocalDate.now().plusDays(2).atStartOfDay();
        List<Meeting> upcoming = meetingRepository.findByStartTimeBetween(now.minusHours(1), endOfTomorrow).stream()
                .filter(m -> m.getStatus() != MeetingStatus.CANCELLED)
                .filter(m -> m.getOrganizer().getUserId().equals(user.getUserId())
                        || m.getAttendees().stream().anyMatch(a -> a.getUser().getUserId().equals(user.getUserId())))
                .limit(5)
                .toList();

        if (upcoming.isEmpty()) {
            return Map.of("reply", "📅 You have no upcoming meetings in the next 48 hours.", "keyboard", List.of());
        }

        StringBuilder sb = new StringBuilder("📅 *Your Upcoming Meetings:*\n\n");
        List<List<Map<String, String>>> keyboard = new ArrayList<>();

        for (Meeting m : upcoming) {
            sb.append("• *#").append(m.getMeetingId()).append("* ").append(m.getTitle())
                    .append("\n  📍 ").append(m.getRoom().getName())
                    .append(" | 🕒 ").append(m.getStartTime().format(TIME_FMT))
                    .append("–").append(m.getEndTime().format(TIME_FMT))
                    .append(" [").append(m.getStatus()).append("]\n\n");

            List<Map<String, String>> row = new ArrayList<>();
            row.add(Map.of("text", "✅ Accept #" + m.getMeetingId(), "callback_data", "rsvp:" + m.getMeetingId() + ":ACCEPTED"));
            row.add(Map.of("text", "📍 Check In #" + m.getMeetingId(), "callback_data", "checkin:" + m.getMeetingId()));
            keyboard.add(row);
        }

        return Map.of("reply", sb.toString(), "keyboard", keyboard);
    }

    private Map<String, Object> buildTasksResponse(User user) {
        List<ActionItemDTO> tasks = actionItemService.getByUser(user.getUserId(), null).stream()
                .filter(t -> t.getStatus() != ActionItemStatus.COMPLETED && t.getStatus() != ActionItemStatus.SKIPPED)
                .limit(6)
                .toList();

        if (tasks.isEmpty()) {
            return Map.of("reply", "✅ You have no open action items or support tasks!", "keyboard", List.of());
        }

        StringBuilder sb = new StringBuilder("📝 *Your Open Tasks:*\n\n");
        List<List<Map<String, String>>> keyboard = new ArrayList<>();

        for (ActionItemDTO t : tasks) {
            sb.append("• *#").append(t.getItemId()).append("* [").append(t.getTaskType()).append("] ")
                    .append(t.getTaskDescription())
                    .append(" (").append(t.getStatus()).append(")\n");

            keyboard.add(List.of(
                    Map.of("text", "▶ In Progress #" + t.getItemId(), "callback_data", "task:" + t.getItemId() + ":IN_PROGRESS"),
                    Map.of("text", "✔ Done #" + t.getItemId(), "callback_data", "task:" + t.getItemId() + ":COMPLETED")
            ));
        }

        return Map.of("reply", sb.toString(), "keyboard", keyboard);
    }

    private String handleBookCommand(User user, String text) {
        String[] parts = text.split("\\s+", 4);
        if (parts.length < 4) {
            List<Room> rooms = roomRepository.findAll();
            StringBuilder roomList = new StringBuilder("ℹ️ Usage: `/book <RoomID> <HH:mm-HH:mm> <Title>`\n*Rooms:*\n");
            for (Room r : rooms) {
                roomList.append("• `").append(r.getRoomId()).append("` — ").append(r.getName()).append(" (Cap ").append(r.getCapacity()).append(")\n");
            }
            return roomList.toString();
        }

        Long roomId = Long.parseLong(parts[1]);
        String[] times = parts[2].split("-");
        if (times.length != 2) {
            return "❌ Invalid time range. Use `HH:mm-HH:mm` (e.g. `14:00-15:00`).";
        }
        LocalDate today = LocalDate.now();
        LocalDateTime start = LocalDateTime.of(today, LocalTime.parse(times[0]));
        LocalDateTime end = LocalDateTime.of(today, LocalTime.parse(times[1]));
        String title = parts[3].trim();

        MeetingCreateRequest req = MeetingCreateRequest.builder()
                .title(title)
                .purpose("Booked via Telegram Bot")
                .organizerId(user.getUserId())
                .roomId(roomId)
                .startTime(start)
                .endTime(end)
                .build();

        MeetingResponse created = meetingService.createMeeting(req);
        return "✅ *Meeting Booked (#" + created.getMeetingId() + ")*\n" +
                "📌 " + created.getTitle() + "\n" +
                "📍 " + created.getRoom().getName() + "\n" +
                "🕒 " + start.format(TIME_FMT) + "–" + end.format(TIME_FMT) + "\n" +
                "Status: `" + created.getStatus() + "`";
    }

    private String handleRsvpCommand(User user, String text) {
        String[] parts = text.split("\\s+");
        if (parts.length < 3) {
            return "ℹ️ Usage: `/rsvp <MeetingID> <accept|decline>`";
        }
        Long meetingId = Long.parseLong(parts[1]);
        AttendeeResponseStatus status = parts[2].toLowerCase().startsWith("acc")
                ? AttendeeResponseStatus.ACCEPTED
                : AttendeeResponseStatus.DECLINED;
        meetingService.updateAttendeeStatus(meetingId, user.getUserId(), status);
        return "✅ RSVP for meeting #" + meetingId + " recorded as *" + status + "*.";
    }

    private String handleCancelCommand(User user, String text) {
        String[] parts = text.split("\\s+");
        if (parts.length < 2) {
            return "ℹ️ Usage: `/cancel <MeetingID>`";
        }
        Long meetingId = Long.parseLong(parts[1]);
        meetingService.cancelMeeting(meetingId, "Cancelled via Telegram Bot by " + user.getName());
        return "🚫 Meeting #" + meetingId + " has been cancelled and resources released.";
    }

    private void setAuthContext(User user) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                user.getEmail(),
                null,
                List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}
