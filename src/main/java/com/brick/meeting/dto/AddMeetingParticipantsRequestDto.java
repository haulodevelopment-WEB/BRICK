package com.brick.meeting.dto;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddMeetingParticipantsRequestDto {
    private List<UUID> requiredUserIds;
    private List<UUID> optionalUserIds;
    private List<UUID> requiredTeamIds;
    private List<UUID> optionalTeamIds;
    private List<UUID> requiredDepartmentIds;
    private List<UUID> optionalDepartmentIds;
    private String note;
}
