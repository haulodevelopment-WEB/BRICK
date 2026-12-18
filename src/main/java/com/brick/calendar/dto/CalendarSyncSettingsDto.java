package com.brick.calendar.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CalendarSyncSettingsDto {
    private boolean syncProjects;
    private boolean syncTasks;
    private boolean syncMilestones;
    private boolean syncMeetings;
    private boolean syncPersonalEvents;
    private boolean syncLeave;
    private boolean syncTeamEvents;
    private String syncDirection;
    private boolean syncDeletions;
    private boolean minimalDescriptions;
    private boolean autoSyncEnabled;
    private Instant updatedAt;
}
