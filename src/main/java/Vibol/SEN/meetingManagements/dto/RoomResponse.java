package Vibol.SEN.meetingManagements.dto;

import Vibol.SEN.meetingManagements.model.enums.RoomStatus;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoomResponse {
    private Long roomId;
    private String name;
    private String location;
    private Integer capacity;
    private RoomStatus status;
    private String siteName;
    private String timezone;
    private Double hourlyRate;
    private Boolean wheelchairAccessible;
    private Boolean hearingLoop;
    private Boolean brailleSignage;
    private Boolean stepFreeAccess;
}
