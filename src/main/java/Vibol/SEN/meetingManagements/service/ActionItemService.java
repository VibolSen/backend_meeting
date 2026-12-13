package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.ActionItemCreateRequest;
import Vibol.SEN.meetingManagements.dto.ActionItemDTO;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.ActionItem;
import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.Staff;
import Vibol.SEN.meetingManagements.model.User;
import Vibol.SEN.meetingManagements.model.enums.ActionItemStatus;
import Vibol.SEN.meetingManagements.model.enums.NotificationType;
import Vibol.SEN.meetingManagements.model.enums.TaskType;
import Vibol.SEN.meetingManagements.repository.ActionItemRepository;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import Vibol.SEN.meetingManagements.repository.StaffRepository;
import Vibol.SEN.meetingManagements.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
@Slf4j
public class ActionItemService {

    private final ActionItemRepository actionItemRepository;
    private final MeetingRepository meetingRepository;
    private final UserRepository userRepository;
    private final StaffRepository staffRepository;
    private final UserService userService;
    private final NotificationService notificationService;

    @Transactional(readOnly = true)
    public List<ActionItemDTO> getByMeeting(Long meetingId) {
        return actionItemRepository.findByMeeting_MeetingId(meetingId).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ActionItemDTO> getByUser(Long userId, ActionItemStatus status) {
        List<ActionItem> items = (status != null)
                ? actionItemRepository.findByAssignee_UserIdAndStatus(userId, status)
                : actionItemRepository.findByAssignee_UserId(userId);
        return items.stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public ActionItemDTO createActionItem(Long meetingId, ActionItemCreateRequest request) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));

        User assignee = null;
        if (request.getAssigneeId() != null) {
            assignee = userRepository.findById(request.getAssigneeId()).orElse(null);
        }

        Staff assignedStaff = null;
        if (request.getStaffId() != null) {
            assignedStaff = staffRepository.findById(request.getStaffId()).orElse(null);
            if (assignee == null && assignedStaff != null && assignedStaff.getUser() != null) {
                assignee = assignedStaff.getUser();
            }
        }

        ActionItem actionItem = ActionItem.builder()
                .meeting(meeting)
                .assignee(assignee)
                .assignedStaff(assignedStaff)
                .taskType(request.getTaskType() != null ? request.getTaskType() : TaskType.ACTION_ITEM)
                .taskDescription(request.getTaskDescription())
                .dueDate(request.getDueDate())
                .status(ActionItemStatus.PENDING)
                .build();

        ActionItem saved = actionItemRepository.save(actionItem);

        // Notify assignee
        if (assignee != null) {
            notificationService.createNotification(
                    meeting,
                    assignee,
                    NotificationType.REMINDER,
                    "New Action Item assigned to you for '" + meeting.getTitle() + "': " + request.getTaskDescription()
            );
        }

        return mapToDTO(saved);
    }

    public ActionItemDTO updateStatus(Long itemId, ActionItemStatus status) {
        ActionItem item = actionItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Action item not found with ID: " + itemId));

        item.setStatus(status);
        ActionItem saved = actionItemRepository.save(item);
        return mapToDTO(saved);
    }

    public void deleteActionItem(Long itemId) {
        if (!actionItemRepository.existsById(itemId)) {
            throw new ResourceNotFoundException("Action item not found with ID: " + itemId);
        }
        actionItemRepository.deleteById(itemId);
    }

    @Transactional(readOnly = true)
    public List<ActionItemDTO> getByStaffOrUser(Long staffId, Long userId) {
        Map<Long, ActionItem> merged = new LinkedHashMap<>();
        if (staffId != null) {
            for (ActionItem item : actionItemRepository.findByAssignedStaff_StaffId(staffId)) {
                merged.put(item.getItemId(), item);
            }
        }
        if (userId != null) {
            for (ActionItem item : actionItemRepository.findByAssignee_UserId(userId)) {
                merged.put(item.getItemId(), item);
            }
        }
        return merged.values().stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ActionItemDTO> getOverdueItems() {
        List<ActionItemStatus> closed = List.of(ActionItemStatus.COMPLETED, ActionItemStatus.SKIPPED);
        return actionItemRepository.findByDueDateBeforeAndStatusNotIn(LocalDate.now(), closed).stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    public List<ActionItemDTO> carryOverFromPreviousInSeries(Long targetMeetingId) {
        Meeting target = meetingRepository.findById(targetMeetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + targetMeetingId));
        if (target.getRecurringSeries() == null) {
            return List.of();
        }
        Long seriesId = target.getRecurringSeries().getSeriesId();
        List<Meeting> previousMeetings = meetingRepository.findByRecurringSeries_SeriesIdOrderByStartTimeAsc(seriesId).stream()
                .filter(m -> m.getStartTime().isBefore(target.getStartTime()))
                .sorted((a, b) -> b.getStartTime().compareTo(a.getStartTime()))
                .collect(Collectors.toList());
        if (previousMeetings.isEmpty()) {
            return List.of();
        }
        Meeting prev = previousMeetings.get(0);
        List<ActionItemStatus> closed = List.of(ActionItemStatus.COMPLETED, ActionItemStatus.SKIPPED);
        List<ActionItem> openItems = actionItemRepository.findByMeeting_MeetingIdAndStatusNotIn(prev.getMeetingId(), closed);
        List<ActionItemDTO> carried = new ArrayList<>();
        for (ActionItem src : openItems) {
            ActionItem copy = ActionItem.builder()
                    .meeting(target)
                    .assignee(src.getAssignee())
                    .assignedStaff(src.getAssignedStaff())
                    .taskType(src.getTaskType() != null ? src.getTaskType() : TaskType.ACTION_ITEM)
                    .taskDescription(src.getTaskDescription())
                    .dueDate(src.getDueDate())
                    .status(ActionItemStatus.PENDING)
                    .build();
            carried.add(mapToDTO(actionItemRepository.save(copy)));
        }
        return carried;
    }

    private ActionItemDTO mapToDTO(ActionItem item) {
        return ActionItemDTO.builder()
                .itemId(item.getItemId())
                .meetingId(item.getMeeting().getMeetingId())
                .meetingTitle(item.getMeeting().getTitle())
                .assignee(item.getAssignee() != null ? userService.mapToDTO(item.getAssignee()) : null)
                .staffId(item.getAssignedStaff() != null ? item.getAssignedStaff().getStaffId() : null)
                .staffName(item.getAssignedStaff() != null ? item.getAssignedStaff().getName() : null)
                .taskType(item.getTaskType() != null ? item.getTaskType() : TaskType.ACTION_ITEM)
                .taskDescription(item.getTaskDescription())
                .dueDate(item.getDueDate())
                .status(item.getStatus())
                .createdAt(item.getCreatedAt())
                .updatedAt(item.getUpdatedAt())
                .build();
    }
}
