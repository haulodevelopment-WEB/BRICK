package com.brick.inbox.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPreferencesDto {
    private Boolean notifyMentions;
    private Boolean notifyAssignments;
    private Boolean notifyDecisions;
    private Boolean notifyApprovals;
    private Boolean notifyTasks;
    private Boolean notifyProjects;
    private Boolean notifyComments;
    private Boolean notifyTeams;
    private Boolean notifyDepartments;
    private Boolean notifyEmployees;
    private Boolean notifyDocuments;
    private Boolean notifySystem;
    private Boolean notifyDeadlines;
    private Boolean notifyMilestones;
    private Boolean notifyCalendar;
    private Boolean notifyOwnerDeadlines;
    private Boolean notifyLeadDeadlines;
    private Boolean inAppEnabled;
    private Boolean emailEnabled;
    private Boolean pushEnabled;
    private String digestFrequency;
    private Boolean dndEnabled;
    private String dndStart;
    private String dndEnd;
    private Boolean workingHoursOnly;
    private String workingHoursStart;
    private String workingHoursEnd;
    private String timezone;
    private Boolean soundEnabled;
    private String projectReminderDays;
    private String taskReminderDays;
    private Boolean overdueRemindersEnabled;
    private String deadlineRecipientPolicy;
    private Boolean canConfigureOrgDeadlines;
    private List<InboxMuteDto> mutedThreads;
    private List<String> lockedCategories;
}
