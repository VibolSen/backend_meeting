package Vibol.SEN.meetingManagements.repository;

import Vibol.SEN.meetingManagements.model.MeetingPollVote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MeetingPollVoteRepository extends JpaRepository<MeetingPollVote, Long> {
    Optional<MeetingPollVote> findByPoll_PollIdAndVoter_UserId(Long pollId, Long voterId);
}
