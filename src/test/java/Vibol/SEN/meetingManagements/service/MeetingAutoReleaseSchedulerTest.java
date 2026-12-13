package Vibol.SEN.meetingManagements.service;

import Vibol.SEN.meetingManagements.model.Meeting;
import Vibol.SEN.meetingManagements.model.Room;
import Vibol.SEN.meetingManagements.model.enums.MeetingStatus;
import Vibol.SEN.meetingManagements.repository.MeetingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MeetingAutoReleaseSchedulerTest {

    @Mock private MeetingRepository meetingRepository;
    @Mock private MeetingService meetingService;
    @Mock private SystemSettingService systemSettingService;

    @InjectMocks
    private MeetingAutoReleaseScheduler scheduler;

    @Test
    void autoRelease_disabledWhenGraceMinutesZero() {
        when(systemSettingService.getInt("booking.no_show_auto_release_minutes", 15)).thenReturn(0);

        scheduler.autoReleaseUncheckedMeetings();

        verifyNoInteractions(meetingRepository, meetingService);
    }

    @Test
    void autoRelease_cancelsUncheckedMeetingsPastGracePeriod() {
        when(systemSettingService.getInt("booking.no_show_auto_release_minutes", 15)).thenReturn(15);

        Meeting noShow = Meeting.builder()
                .meetingId(99L)
                .title("Unattended Sync")
                .room(Room.builder().roomId(1L).name("Room A").build())
                .status(MeetingStatus.CONFIRMED)
                .build();

        when(meetingRepository.findUncheckedMeetingsPastDeadline(eq(MeetingStatus.CONFIRMED), any(LocalDateTime.class), any(LocalDateTime.class)))
                .thenReturn(List.of(noShow));

        scheduler.autoReleaseUncheckedMeetings();

        verify(meetingService).cancelMeeting(eq(99L), contains("AUTO_RELEASE_NO_SHOW"));
    }
}
