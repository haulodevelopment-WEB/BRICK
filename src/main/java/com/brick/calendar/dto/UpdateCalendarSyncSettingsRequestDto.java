package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateCalendarSyncSettingsRequestDto {
    private Boolean syncProjects;
    private Boolean syncTasks;
    private Boolean syncMilestones;
    private Boolean syncMeetings;
    private Boolean syncPersonalEvents;
    private Boolean syncLeave;
    private Boolean syncTeamEvents;
    private String syncDirection;
    private Boolean syncDeletions;
    private Boolean minimalDescriptions;
    private Boolean autoSyncEnabled;
}
