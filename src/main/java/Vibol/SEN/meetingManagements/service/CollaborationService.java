package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.dto.CollaborationDTOs.*;
import Vibol.SEN.meetingManagements.exception.BadRequestException;
import Vibol.SEN.meetingManagements.exception.ResourceNotFoundException;
import Vibol.SEN.meetingManagements.model.*;
import Vibol.SEN.meetingManagements.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class CollaborationService {

    private final MeetingTemplateRepository templateRepository;
    private final AgendaItemRepository agendaItemRepository;
    private final MeetingPollRepository pollRepository;
    private final MeetingPollVoteRepository pollVoteRepository;
    private final MeetingFeedbackRepository feedbackRepository;
    private final MeetingChatMessageRepository chatMessageRepository;
    private final MeetingRepository meetingRepository;
    private final UserRepository userRepository;

    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            throw new AccessDeniedException("Authentication required");
        }
        return userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    // ---- MEETING TEMPLATES ----
    @Transactional(readOnly = true)
    public List<MeetingTemplateDTO> getAllTemplates() {
        return templateRepository.findAll().stream()
                .map(this::mapTemplate)
                .collect(Collectors.toList());
    }

    public MeetingTemplateDTO createTemplate(MeetingTemplateDTO req) {
        User creator = getCurrentUser();
        MeetingTemplate t = MeetingTemplate.builder()
                .name(req.getName().trim())
                .description(req.getDescription())
                .defaultPurpose(req.getDefaultPurpose())
                .defaultDurationMinutes(req.getDefaultDurationMinutes() != null ? req.getDefaultDurationMinutes() : 30)
                .minCapacity(req.getMinCapacity() != null ? req.getMinCapacity() : 4)
                .defaultAgendaItems(req.getDefaultAgendaItems())
                .defaultMaterialNames(req.getDefaultMaterialNames())
                .createdBy(creator)
                .build();
        return mapTemplate(templateRepository.save(t));
    }

    public void deleteTemplate(Long id) {
        if (!templateRepository.existsById(id)) {
            throw new ResourceNotFoundException("Template not found with ID: " + id);
        }
        templateRepository.deleteById(id);
    }

    // ---- TIME-BOXED AGENDA BUILDER ----
    @Transactional(readOnly = true)
    public List<AgendaItemDTO> getAgenda(Long meetingId) {
        return agendaItemRepository.findByMeeting_MeetingIdOrderByOrderIndexAscAgendaItemIdAsc(meetingId).stream()
                .map(a -> AgendaItemDTO.builder()
                        .agendaItemId(a.getAgendaItemId())
                        .meetingId(meetingId)
                        .title(a.getTitle())
                        .durationMinutes(a.getDurationMinutes())
                        .presenterName(a.getPresenterName())
                        .orderIndex(a.getOrderIndex())
                        .notes(a.getNotes())
                        .build())
                .collect(Collectors.toList());
    }

    public AgendaItemDTO addAgendaItem(Long meetingId, AgendaItemDTO req) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));
        List<AgendaItem> existing = agendaItemRepository.findByMeeting_MeetingIdOrderByOrderIndexAscAgendaItemIdAsc(meetingId);
        AgendaItem item = AgendaItem.builder()
                .meeting(meeting)
                .title(req.getTitle().trim())
                .durationMinutes(req.getDurationMinutes() != null && req.getDurationMinutes() > 0 ? req.getDurationMinutes() : 10)
                .presenterName(req.getPresenterName())
                .orderIndex(req.getOrderIndex() != null ? req.getOrderIndex() : existing.size() + 1)
                .notes(req.getNotes())
                .build();
        AgendaItem saved = agendaItemRepository.save(item);
        return AgendaItemDTO.builder()
                .agendaItemId(saved.getAgendaItemId())
                .meetingId(meetingId)
                .title(saved.getTitle())
                .durationMinutes(saved.getDurationMinutes())
                .presenterName(saved.getPresenterName())
                .orderIndex(saved.getOrderIndex())
                .notes(saved.getNotes())
                .build();
    }

    public void deleteAgendaItem(Long agendaItemId) {
        if (!agendaItemRepository.existsById(agendaItemId)) {
            throw new ResourceNotFoundException("Agenda item not found with ID: " + agendaItemId);
        }
        agendaItemRepository.deleteById(agendaItemId);
    }

    // ---- IN-MEETING QUICK POLLS ----
    @Transactional(readOnly = true)
    public List<PollDTO> getPolls(Long meetingId) {
        User current = getCurrentUser();
        return pollRepository.findByMeeting_MeetingIdOrderByCreatedAtDesc(meetingId).stream()
                .map(p -> mapPoll(p, current.getUserId()))
                .collect(Collectors.toList());
    }

    public PollDTO createPoll(Long meetingId, PollCreateRequest req) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));
        List<String> cleanOptions = req.getOptions().stream()
                .map(s -> s != null ? s.trim() : "")
                .filter(s -> !s.isEmpty())
                .distinct()
                .collect(Collectors.toList());
        if (cleanOptions.size() < 2) {
            throw new BadRequestException("A poll requires at least 2 distinct non-empty options.");
        }

        User creator = getCurrentUser();
        MeetingPoll poll = MeetingPoll.builder()
                .meeting(meeting)
                .question(req.getQuestion().trim())
                .createdBy(creator)
                .isClosed(false)
                .build();

        for (String optText : cleanOptions) {
            poll.getOptions().add(MeetingPollOption.builder()
                    .poll(poll)
                    .optionText(optText)
                    .votesCount(0)
                    .build());
        }
        return mapPoll(pollRepository.save(poll), creator.getUserId());
    }

    public PollDTO votePoll(Long pollId, Long optionId) {
        MeetingPoll poll = pollRepository.findById(pollId)
                .orElseThrow(() -> new ResourceNotFoundException("Poll not found with ID: " + pollId));
        if (Boolean.TRUE.equals(poll.getIsClosed())) {
            throw new BadRequestException("This poll is closed and no longer accepts votes.");
        }
        MeetingPollOption targetOption = poll.getOptions().stream()
                .filter(o -> o.getOptionId().equals(optionId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Poll option not found with ID: " + optionId));

        User voter = getCurrentUser();
        MeetingPollVote existingVote = pollVoteRepository.findByPoll_PollIdAndVoter_UserId(pollId, voter.getUserId()).orElse(null);

        if (existingVote != null) {
            if (!existingVote.getOption().getOptionId().equals(optionId)) {
                MeetingPollOption oldOpt = existingVote.getOption();
                oldOpt.setVotesCount(Math.max(0, (oldOpt.getVotesCount() != null ? oldOpt.getVotesCount() : 1) - 1));
                targetOption.setVotesCount((targetOption.getVotesCount() != null ? targetOption.getVotesCount() : 0) + 1);
                existingVote.setOption(targetOption);
                pollVoteRepository.save(existingVote);
            }
        } else {
            targetOption.setVotesCount((targetOption.getVotesCount() != null ? targetOption.getVotesCount() : 0) + 1);
            pollVoteRepository.save(MeetingPollVote.builder()
                    .poll(poll)
                    .option(targetOption)
                    .voter(voter)
                    .build());
        }
        return mapPoll(pollRepository.save(poll), voter.getUserId());
    }

    public PollDTO closePoll(Long pollId) {
        MeetingPoll poll = pollRepository.findById(pollId)
                .orElseThrow(() -> new ResourceNotFoundException("Poll not found with ID: " + pollId));
        poll.setIsClosed(true);
        User current = getCurrentUser();
        return mapPoll(pollRepository.save(poll), current.getUserId());
    }

    // ---- POST-MEETING FEEDBACK ----
    @Transactional(readOnly = true)
    public FeedbackSummaryDTO getFeedback(Long meetingId) {
        List<MeetingFeedback> list = feedbackRepository.findByMeeting_MeetingIdOrderBySubmittedAtDesc(meetingId);
        double avg = list.isEmpty()
                ? 0.0
                : Math.round(list.stream().mapToInt(f -> f.getRating() != null ? f.getRating() : 0).average().orElse(0.0) * 10.0) / 10.0;
        List<FeedbackItemDTO> items = list.stream()
                .map(f -> FeedbackItemDTO.builder()
                        .feedbackId(f.getFeedbackId())
                        .userId(f.getUser().getUserId())
                        .userName(f.getUser().getName())
                        .rating(f.getRating())
                        .comments(f.getComments())
                        .submittedAt(f.getSubmittedAt())
                        .build())
                .collect(Collectors.toList());
        return FeedbackSummaryDTO.builder()
                .averageRating(avg)
                .totalResponses(items.size())
                .items(items)
                .build();
    }

    public FeedbackSummaryDTO submitFeedback(Long meetingId, FeedbackRequest req) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));
        User user = getCurrentUser();
        MeetingFeedback fb = feedbackRepository.findByMeeting_MeetingIdAndUser_UserId(meetingId, user.getUserId())
                .orElseGet(() -> MeetingFeedback.builder()
                        .meeting(meeting)
                        .user(user)
                        .build());
        fb.setRating(req.getRating());
        fb.setComments(req.getComments());
        feedbackRepository.save(fb);
        return getFeedback(meetingId);
    }

    // ---- PER-MEETING CHAT ----
    @Transactional(readOnly = true)
    public List<ChatMessageDTO> getChatMessages(Long meetingId) {
        return chatMessageRepository.findByMeeting_MeetingIdOrderByCreatedAtAsc(meetingId).stream()
                .map(m -> ChatMessageDTO.builder()
                        .messageId(m.getMessageId())
                        .meetingId(meetingId)
                        .senderUserId(m.getSender().getUserId())
                        .senderName(m.getSender().getName())
                        .senderRole(m.getSender().getRole() != null ? m.getSender().getRole().name() : "EMPLOYEE")
                        .content(m.getContent())
                        .createdAt(m.getCreatedAt())
                        .build())
                .collect(Collectors.toList());
    }

    public ChatMessageDTO postChatMessage(Long meetingId, ChatMessageDTO req) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found with ID: " + meetingId));
        User sender = getCurrentUser();
        MeetingChatMessage msg = MeetingChatMessage.builder()
                .meeting(meeting)
                .sender(sender)
                .content(req.getContent().trim())
                .build();
        MeetingChatMessage saved = chatMessageRepository.save(msg);
        return ChatMessageDTO.builder()
                .messageId(saved.getMessageId())
                .meetingId(meetingId)
                .senderUserId(sender.getUserId())
                .senderName(sender.getName())
                .senderRole(sender.getRole() != null ? sender.getRole().name() : "EMPLOYEE")
                .content(saved.getContent())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    private MeetingTemplateDTO mapTemplate(MeetingTemplate t) {
        return MeetingTemplateDTO.builder()
                .templateId(t.getTemplateId())
                .name(t.getName())
                .description(t.getDescription())
                .defaultPurpose(t.getDefaultPurpose())
                .defaultDurationMinutes(t.getDefaultDurationMinutes())
                .minCapacity(t.getMinCapacity())
                .defaultAgendaItems(t.getDefaultAgendaItems())
                .defaultMaterialNames(t.getDefaultMaterialNames())
                .createdByName(t.getCreatedBy() != null ? t.getCreatedBy().getName() : "System")
                .createdAt(t.getCreatedAt())
                .build();
    }

    private PollDTO mapPoll(MeetingPoll p, Long currentUserId) {
        Long votedOptionId = pollVoteRepository.findByPoll_PollIdAndVoter_UserId(p.getPollId(), currentUserId)
                .map(v -> v.getOption().getOptionId())
                .orElse(null);
        List<PollOptionDTO> opts = p.getOptions().stream()
                .map(o -> PollOptionDTO.builder()
                        .optionId(o.getOptionId())
                        .optionText(o.getOptionText())
                        .votesCount(o.getVotesCount() != null ? o.getVotesCount() : 0)
                        .build())
                .collect(Collectors.toList());
        int totalVotes = opts.stream().mapToInt(o -> o.getVotesCount() != null ? o.getVotesCount() : 0).sum();
        return PollDTO.builder()
                .pollId(p.getPollId())
                .meetingId(p.getMeeting().getMeetingId())
                .question(p.getQuestion())
                .createdByName(p.getCreatedBy() != null ? p.getCreatedBy().getName() : "Organizer")
                .isClosed(Boolean.TRUE.equals(p.getIsClosed()))
                .createdAt(p.getCreatedAt())
                .userVotedOptionId(votedOptionId)
                .totalVotes(totalVotes)
                .options(opts)
                .build();
    }
}
